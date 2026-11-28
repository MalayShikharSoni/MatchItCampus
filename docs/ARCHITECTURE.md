# Architecture

MatchIt Campus is a single-module Android app. It follows MVVM with a repository layer, and
**Room is the single source of truth**: screens only ever read Room, and Firestore is a sync
target behind it. Dependencies are wired by hand in `di/AppContainer.kt`.

## 1. Layers

```mermaid
flowchart TB
    subgraph UI["UI layer (ui/)"]
        Route["XxxRoute<br/>(collects state, handles events)"]
        Screen["XxxScreen<br/>(stateless composable)"]
        VM["XxxViewModel<br/>UiState: StateFlow · events: SharedFlow<br/>SavedStateHandle"]
        Route --> Screen
        Route --> VM
    end

    subgraph Data["Data layer (data/)"]
        Repos["Repositories<br/>Item · Claim · Zone · Auth · Match · Photo"]
        Room[("Room<br/>items · claims · campus_zones<br/>users · matches")]
        Sync["SyncManager<br/>+ ConnectivityObserver"]
        Remote["Firestore data sources<br/>DTOs + mappers"]
        Prefs["DataStore<br/>SyncPreferences"]
    end

    subgraph Domain["Domain (domain/) — plain Kotlin"]
        Models["Item · Claim · CampusZone · MatchResult"]
        Matching["MatchScorer · VectorMath · KeywordSimilarity<br/>TextNormalizer · SearchScorer · MatchWeights"]
    end

    subgraph Platform["Platform wrappers"]
        ML["ml/TextEmbedderHelper<br/>(MediaPipe)"]
        Loc["location/<br/>LocationClient · GeocoderClient · ZoneResolver"]
    end

    Firestore[("Cloud Firestore<br/>+ Firebase Auth")]

    VM --> Repos
    VM --> Loc
    Repos --> Room
    Repos --> Matching
    Repos --> ML
    Sync --> Room
    Sync --> Remote
    Sync --> Prefs
    Remote --> Firestore
    Repos -.uses.-> Models
```

| Layer | Rule |
|---|---|
| **Screens** | Each screen has a stateful `XxxRoute` and a stateless `XxxScreen(state, callbacks)`. The `Route` collects the ViewModel's `StateFlow` with `collectAsStateWithLifecycle` and turns one-shot events into snackbars or navigation in a `LaunchedEffect`. The `Screen` can be previewed and UI-tested with any state. |
| **ViewModels** | Hold the screen's state as one immutable `UiState` built with `combine`, and expose one-shot events as a `SharedFlow`. They're created by `viewModelFactory { initializer { … } }`, which reads the `AppContainer` from the `Application`. Drafts that must survive process death go in `SavedStateHandle`. Home and Post depend on small interfaces (`FeedDataSource`, `PostItemDataSource`) so they can be tested with fakes. |
| **Repositories** | The only way to change data. They write to Room and mark rows `PENDING_UPLOAD` / `PENDING_DELETE`. They never call Firestore or `SyncManager` directly, which keeps them free of dependency cycles. |
| **Domain** | Plain Kotlin with no Android imports. All matching logic is here and runs in JVM unit tests. |
| **Platform wrappers** | `TextEmbedderHelper` is the only class that imports MediaPipe (behind the `Embedder` interface). `LocationClient` and `GeocoderClient` wrap Play Services and `android.location.Geocoder`. |

### Manual dependency injection

`MatchItApp.onCreate` creates one `AppContainer`. The container builds the database, Firestore
(with a **memory-only cache**, so Room is the only thing on disk), the repositories, the
embedder and the location clients. It also owns `applicationScope =
CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler)`, which runs work
that must outlive a screen (sync, embeddings, logout clean-up). One failing job is logged by the
handler and doesn't cancel the others.

## 2. Offline-first sync

```mermaid
sequenceDiagram
    participant UI as Screen / ViewModel
    participant Repo as Repository
    participant Room
    participant Sync as SyncManager
    participant FS as Firestore

    UI->>Repo: saveItem(item)
    Repo->>Room: upsert (syncState = PENDING_UPLOAD)
    Room-->>UI: Flow emits the new row (shown immediately)
    Room-->>Sync: unsynced count > 0
    Note over Sync: combine(counts, isOnline) + debounce(500)
    Sync->>FS: set items/{id} (updatedAt = server time)
    FS-->>Sync: ok
    Sync->>Room: markSynced(id) if unchanged meanwhile
    FS-->>Sync: snapshot listener: items changed since lastSync
    Sync->>Room: merge (last-write-wins, SyncMerge)
    Room-->>UI: Flow emits
```

**Writing.** A local write never waits for the network. The row is saved with
`PENDING_UPLOAD`, and `SyncManager` watches the unsynced counts in Room together with
`ConnectivityObserver.isOnline` (a `callbackFlow` over `ConnectivityManager`). When there's
something to send and the network is up, it pushes each row on its own (one rejected row doesn't
block the rest) and then marks it `SYNCED`, but only if the row wasn't edited during the upload.

**Deleting.** A delete marks the row `PENDING_DELETE`. The push writes `deleted: true` to the
Firestore document (a **tombstone**) and then removes the local row. A real document delete
would never reach other phones, because they only ask for documents changed since their last
sync, and a deleted document doesn't show up in that query.

**Reading.** While a user is signed in **and** the app is in the foreground, a sync session runs
three child coroutines in one `coroutineScope`:

1. the push loop above;
2. an item listener: `updatedAt > lastItemSync`, ordered, at most 200 documents per page. The
   sync point is stored in DataStore and moves forward after each page;
3. two claim listeners: claims where I'm the claimant and claims where I'm the finder.

The session is started by `combine(authState uid, ProcessLifecycleOwner foreground)` +
`collectLatest`. Logging out or sending the app to the background cancels the session, and each
listener's `awaitClose` removes its Firestore registration, so nothing keeps listening.

**Conflicts.** `SyncMerge` (pure, unit-tested) keeps the newer of the local and remote rows by
`updatedAt`. A local row that is still `PENDING_UPLOAD` and newer than the remote one is never
overwritten. Embeddings and the local photo path are kept when the text didn't change.

**Quota.** The Spark plan allows 50k reads and 20k writes a day. Only changed documents are
read (incremental `updatedAt` queries), pushes are debounced, and photos live in their own
`itemPhotos` collection, so the feed never downloads image bytes. A photo is downloaded once,
when its item is first opened, and cached in `filesDir/photos/`.

**Timestamps.** Every document has `updatedAt` (server time, checked by the rules) and
`updatedAtMillis` (the phone's clock). Server time drives "changed since", because a phone
with a wrong clock can't skew it. The phone time drives last-write-wins against Room, which
uses the same clock.

## 3. Matching

```mermaid
flowchart LR
    New["Item saved or synced<br/>(embedding = null)"] --> Watch["MatchRepository watches<br/>ItemDao.observeNeedingEmbedding()"]
    Watch --> Text["TextNormalizer.forEmbedding<br/>title. category. colour. description"]
    Text --> Embed["TextEmbedderHelper.embed<br/>(Dispatchers.Default, L2-normalised)"]
    Embed --> Store["Room: embedding BLOB + embeddingVersion"]
    Store --> Score["MatchScorer.rank against OPEN items<br/>of the opposite type"]
    Score --> Cache["matches table<br/>(both directions)"]
    Cache --> Detail["Item detail:<br/>observeMatches(itemId) → top 5"]
```

**Embeddings stay on the phone.** They're never written to Firestore. Each phone embeds the
items it receives, which keeps documents small, saves quota, and means a model upgrade only
needs `TextEmbedderHelper.MODEL_VERSION` raised: vectors from another version count as
missing and are recomputed. Vectors are stored as little-endian `FloatArray` BLOBs (100 floats =
400 bytes), which is smaller and faster to read than the same numbers as JSON text, and needs no
parsing.

**Scoring** (`domain/matching/MatchScorer.kt`):

- **Hard filters** (fail any and there's no match): opposite types, both OPEN, different
  owners, found no more than 1 day before lost, at most 30 days apart.
- **Components**, each from 0 to 1:
  - text: cosine similarity of the embeddings (`VectorMath.cosine`), or keyword Jaccard
    (`KeywordSimilarity`) if either embedding is missing, flagged as a fallback;
  - category: 1 if the same, 0.3 if either is Other, else 0;
  - location: 1 in the same zone, else falling to 0 over 1 km, 0.5 if unknown;
  - date: falling from 1 to 0 over 14 days.
- **Total** = 0.60 text + 0.15 category + 0.15 location + 0.10 date (`MatchWeights`).

There's no fixed score threshold. On the real model, unrelated short descriptions still
scored 0.56–0.90 cosine, so a cut-off would either hide true matches or show junk. Instead each
item shows its **best 5**, ordered, each with a "why this match" breakdown built by
`ui/detail/MatchExplanation.kt` from the stored components.

**Search** on the Home feed is the same idea for a typed query: `debounce(300)` →
`distinctUntilChanged()` → `mapLatest { embed query + rank }`. `SearchScorer` adds a bonus for
an exact substring hit, so typing an exact title still puts it first.

## 4. Claims: each user writes only their own documents

The security rules allow a user to change only documents they own. That shapes the claims flow:
nobody ever writes someone else's item.

```mermaid
sequenceDiagram
    participant A as Aman's phone (lost it)
    participant FS as Firestore
    participant R as Riya's phone (found it)

    A->>FS: create claims/{id}<br/>status PENDING, answer, optional lostItemId
    FS-->>R: claim listener (finderId == Riya)
    R->>R: found item → CLAIM_PENDING (her own document)<br/>badge on the Claims tab + snackbar
    R->>FS: claim → ACCEPTED, found item → RETURNED,<br/>other pending claims on it → REJECTED
    FS-->>A: claim listener (claimantId == Aman)
    A->>A: sees ACCEPTED → marks his linked<br/>lost item RETURNED (his own document)
    A->>FS: lost item RETURNED
```

- **Creating a claim** (`ClaimRepository.createClaim`): only by someone who isn't the finder, and
  always PENDING. The claimant can't change the found item, so its CLAIM_PENDING status is set by
  the **finder's** phone when it sees the claim (`ClaimRepository.refreshFoundItemStatus`). If the
  claim is rejected or cancelled and no other claim is pending, the item goes back to OPEN.
- **Accepting** (`ClaimRepository.acceptClaim`) runs in one Room transaction: the claim becomes
  ACCEPTED, the found item RETURNED, and every other pending claim on that item REJECTED.
- **The claimant's lost item** is marked RETURNED by the claimant's own phone, in
  `SyncManager.applyClaims` → `markLostItemReturned`, when it sees its claim accepted.
- **No push notifications:** Cloud Functions need the paid plan. New claims arrive through the
  live listener while the app is open, and `SyncManager.events` (a `SharedFlow`) shows a
  snackbar with a "View" action.

The rules (`firebase/firestore.rules`) enforce all of this on the server: claims can only be
created as PENDING by the claimant, the finder may set ACCEPTED/REJECTED, the claimant may set
CANCELLED, and no other field may change.

## 5. Location and maps

- `LocationClient.currentLocation()` gets one fused fix with a 10 s `withTimeoutOrNull`;
  `locationUpdates()` is a `callbackFlow` that removes its callback in `awaitClose`.
- `GeocoderClient` uses the listener API on Android 13+ and the blocking call on
  `Dispatchers.IO` below that. It handles a missing geocoder and empty results.
- `ZoneResolver.nearestZone` suggests the closest **real** (non-placeholder) zone containing a
  point. Placeholder zones are never suggested and never drawn.
- Maps use MapLibre Compose with the OpenFreeMap "liberty" style. We use it instead of Google
  Maps Compose because it needs no API key or billing account. Items are a GeoJSON source drawn
  with `CircleLayer`s (one colour for Lost, one for Found). Zones are metre-accurate polygons
  (`location/MapGeoJson.kt`).
- The Home "Near me" chip sorts the feed by haversine distance (`location/GeoUtils.kt`) from one
  fix, combining location with the data in Room.

## 6. Database versions

| Version | Change | Where |
|---|---|---|
| 1 | items, campus_zones, claims, users, matches | `app/schemas/…/1.json` |
| 2 | `items.color TEXT` (nullable) | `data/local/Migrations.kt` (`MIGRATION_1_2`), `app/schemas/…/2.json`, tested by `MigrationTest` |

There is no destructive fallback: a missing migration would be a crash in testing, not silent
data loss on a user's phone.
