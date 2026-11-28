# Debugging MatchIt Campus

A practical guide using this project. Every class that logs has
`private const val TAG = "MatchIt/<ClassName>"`, and every `catch` logs the exception before it
turns it into a message for the user, so Logcat is the first place to look.

## 1. Logcat

Open **View → Tool Windows → Logcat** in Android Studio and pick the device. The query box at the
top takes filters. Combine them with spaces (all must match).

| Filter | Shows |
|---|---|
| `package:mine` | Only this app's process (start every query with it) |
| `package:mine tag:MatchIt` | Only our own log lines. `tag:` matches part of a tag, so this catches every `MatchIt/…` |
| `package:mine tag:MatchIt/SyncManager` | Sync only: sessions starting/stopping, pushes, pages from Firestore, new claims |
| `package:mine tag:MatchIt/MatchRepository` | Embedding progress and the per-component scores of each item's best matches |
| `package:mine level:error` | Errors only (failed syncs, rule rejections, crashes) |
| `package:mine level:warn tag:MatchIt` | Warnings and errors from our code (e.g. "No embedding for item …; its matches will use keywords") |
| `package:mine is:crash` | Only crashes (`FATAL EXCEPTION`) |
| `tag:AndroidRuntime` | The system's crash report, even if the process has already died |

Useful lines to look for:

| Log line | Meaning |
|---|---|
| `Seeded 17 campus zones` (`MatchIt/ZoneRepository`) | First launch read `campus_zones.json` into Room |
| `Sync session started for <uid>` / `stopped` | Signed in + app in the foreground (or not). Send the app to the background and watch it stop |
| `Push finished: 2 sent, 0 failed` | Local changes reached Firestore |
| `Offline; push postponed until the network is back` | Expected in airplane mode |
| `Items from Firestore: 3 written, 0 deleted, 1 kept local` | A page from the item listener was merged into Room. "kept local" = the local row was newer |
| `Item <id>: N scored pairs from M candidates; best:` followed by score lines | The matching result for one item (text, category, location and date parts) |
| `PERMISSION_DENIED` in an error | Firestore rules rejected a write. Check that `firebase/firestore.rules` is published |

## 2. Breakpoints with the debugger

Run the app with **Run → Debug 'app'** (the bug icon), or attach to a running app with
**Run → Attach Debugger to Android Process**.

### Stepping through matching

1. Open `domain/matching/MatchScorer.kt` and set a breakpoint on the first line of `score(...)`.
2. Optional: right-click the breakpoint and add the **condition**
   `candidate.item.title.contains("earphone", ignoreCase = true)`, so it only stops for one pair
   instead of every candidate.
3. In the app, open a lost item. Its matches are recomputed when the screen opens
   (`MatchRepository.recomputeMatchesFor`), which calls `scoreAll`, and that calls `score` once per candidate.
4. Step over (F8) through the hard filters. If the function returns `null` early, the line it
   returns on tells you which filter excluded the pair (same type, not OPEN, same owner, dates).
5. Watch `textScore`, `categoryScore`, `locationScore` and `dateScore`, then `total`. Add a
   watch on `usedFallback`: `true` means one of the items had no embedding yet and keywords
   were used.

Because `MatchScorer` is plain Kotlin, you can debug the same logic faster in a JVM test: set
the breakpoint, open `app/src/test/…/domain/matching/MatchScorerTest.kt`, and right-click a test →
**Debug**. No device is needed.

### Stepping through sync

Breakpoints in `data/sync/SyncManager.kt`:

| Function | Stops when |
|---|---|
| `pushPending` | Local changes are about to be uploaded (post or edit an item, or Debug tools → Force sync) |
| `applyItemPage` | A page of changed items arrives from Firestore (post from another account/phone) |
| `applyClaims` | Claims arrive. Here an ACCEPTED claim triggers `markLostItemReturned` on the claimant's phone |

Sync runs in coroutines, so use **Resume (F9)** rather than stepping out of `suspend` calls: the
next breakpoint may be hit on another thread. The **Coroutines** tab of the Debug window shows
the running coroutines and what each is suspended on. To compare with Firestore, keep the
Firebase console's Firestore data page open next to the emulator.

## 3. Inspecting the Room database

1. Run the debug build on a device or emulator (API 26+).
2. **View → Tool Windows → App Inspection → Database Inspector**, then pick
   `com.matchitcampus.app`.
3. Open `matchit.db`. The tables are `items`, `claims`, `campus_zones`, `users` and `matches`.
4. Turn on **Live updates** and post an item: a row appears with `syncState = PENDING_UPLOAD`,
   then changes to `SYNCED` once it's uploaded.
5. Try queries in the query tab, for example:

```sql
-- What still needs uploading?
SELECT id, title, syncState FROM items WHERE syncState != 'SYNCED';

-- Which items have no embedding yet?
SELECT id, title FROM items WHERE embedding IS NULL;

-- The best matches for one item, with their parts
SELECT candidateItemId, score, textScore, categoryScore, locationScore, dateScore
FROM matches WHERE sourceItemId = '<item id>' ORDER BY score DESC LIMIT 5;

-- The v2 column added by the migration
SELECT title, color FROM items;
```

You can also edit a cell, for example set an item's `status` to `RETURNED`. The screens update
at once, because they observe Room through `Flow`. That's a quick way to show "Room is the single
source of truth". (Sync won't upload a change made this way, because the row's `syncState`
doesn't change.)

**App Inspection → Network Inspector** doesn't show Firestore traffic (it uses gRPC). Use the
`MatchIt/SyncManager` logs and the Firebase console's **Usage** tab instead.

## 4. Reading a crash: "Throw test exception"

Profile → **Debug tools** → **Throw test exception (closes the app)**. This throws
`DebugTestException` on the main thread from a click handler, exactly as an unexpected bug would.
The app closes, and Logcat (`package:mine is:crash`, or `tag:AndroidRuntime`) shows something like:

```
FATAL EXCEPTION: main
Process: com.matchitcampus.app, PID: 12345
com.matchitcampus.app.ui.debug.DebugTestException: Test exception thrown from Debug tools (crash-analysis practice)
    at com.matchitcampus.app.ui.debug.DebugToolsViewModel.onThrowTestException(DebugToolsViewModel.kt:135)
    at com.matchitcampus.app.ui.debug.DebugToolsScreenKt.DebugToolsRoute$lambda$...(DebugToolsScreen.kt:59)
    at androidx.compose.foundation.ClickablePointerInputNode...
    ...
    at android.os.Looper.loop(Looper.java:...)
    at android.app.ActivityThread.main(ActivityThread.java:...)
```

How to read it:

1. **`FATAL EXCEPTION: main`**: an exception nobody caught reached the top of the **main
   (UI) thread**, so Android killed the process.
2. **The exception line**: the class (`DebugTestException`, which extends `RuntimeException`)
   and its message. For a real bug this is often `NullPointerException`,
   `IllegalStateException` and so on.
3. **The first `at com.matchitcampus.app…` line** is where our code threw: click it in Logcat to
   jump to `DebugToolsViewModel.kt:135`. The lines below it are the callers, going down: our
   screen's click lambda, then Compose's click handling, then Android's main loop.
4. **`Caused by:`** sections (not in this example) appear when one exception wraps another.
   Read the **last** `Caused by:`, because that's the original problem.
5. Lines in `androidx.*`, `kotlinx.*` and `android.*` are libraries and the framework. Skip them
   until you reach our package again.

Exceptions inside coroutines launched in `applicationScope` don't crash the app. They're
caught by the `CoroutineExceptionHandler` in `di/AppContainer.kt` and logged as
`Uncaught exception in applicationScope` under `MatchIt/AppContainer` with the full trace.
That's deliberate: a failed background sync shouldn't close the app.

## 5. Common problems

| Symptom | Where to look |
|---|---|
| Build fails at `processDebugGoogleServices` | `app/google-services.json` is missing (it's git-ignored; copy it in) |
| Unit test fails with `Method … not mocked` | An Android API was called on the JVM. `testOptions.unitTests.isReturnDefaultValues = true` covers `Log`; anything else belongs in an interface with a fake |
| Item stays `PENDING_UPLOAD` | Logcat `level:error tag:MatchIt/SyncManager`: rules not published, signed out, or the row belongs to another account |
| Matches use keywords (`usedFallback`) | `tag:MatchIt/TextEmbedderHelper`: the model failed to load; check `assets/universal_sentence_encoder.tflite` |
| Zones still at the campus centre after editing `campus_zones.json` | Seeding only runs on an empty table: reinstall or clear app data |
| Map tab crashes with `UnsatisfiedLinkError` | The MapLibre OpenGL runtime dependency is missing (see `app/build.gradle.kts`) |
