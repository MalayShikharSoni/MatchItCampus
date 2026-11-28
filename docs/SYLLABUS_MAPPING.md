# CSE226 syllabus mapping

Where each topic of the course is demonstrated in this project. Paths are relative to
`app/src/main/java/com/matchitcampus/app/` unless they start with `app/`, `docs/` or `firebase/`.
Tests are under `app/src/test/…` (JVM) and `app/src/androidTest/…` (device).

A good way to show a topic in a viva: open the file, find the KDoc comment above the class or
function (each one explains *why* the API is used there), then run the screen or test that
exercises it.

## Unit I: Advanced Jetpack Compose

| Topic | Where | What to show |
|---|---|---|
| Material 3 components | `ui/home/HomeScreen.kt` (`PrimaryTabRow`, `FilterChip`, `ExtendedFloatingActionButton`, `PullToRefreshBox`), `ui/post/PostItemScreen.kt` (`SingleChoiceSegmentedButtonRow`, `ExposedDropdownMenuBox`, `DatePickerDialog`), `ui/navigation/MainShell.kt` (`NavigationSuiteScaffold`: bar or rail) | The Post form and the Home feed |
| Material 3 theming | `ui/theme/Theme.kt`, `Color.kt`, `Type.kt` | Dynamic colour on Android 12+, a custom fallback palette, light and dark |
| Bottom sheets | `ui/components/ZonePickerSheet.kt` (zone picker), `ui/detail/ItemDetailScreen.kt` (claim sheet), `ui/map/MapScreen.kt` (marker preview) | Post → Zone; Item → "This is mine"; tap a dot on the Map |
| Dialogs / alert dialogs | `ui/detail/ItemDetailScreen.kt` (delete, accept claim), `ui/profile/ProfileScreen.kt` (logout with unsynced changes), `ui/components/PermissionGate.kt` (permission rationale), `ui/myposts/MyPostsScreen.kt`, `ui/claims/ClaimsScreen.kt` | Delete one of my posts |
| `LaunchedEffect` | `ui/post/PostItemScreen.kt` (collect one-shot events; apply a picked pin once), `ui/navigation/MainShell.kt` (sync snackbars), `ui/components/MatchScoreBar.kt` (start the bar animation) | Post an item → navigates to it |
| `DisposableEffect` | `ui/map/MapScreen.kt` (`MapRoute`: lifecycle observer that starts/stops live location) | Map tab: live dot; background the app and Logcat shows updates stopping |
| `SideEffect` | `ui/theme/Theme.kt` (system-bar icon colour follows the theme after each recomposition) | Switch the phone between light and dark |
| `rememberUpdatedState` | `ui/post/PostItemScreen.kt`, `ui/detail/ItemDetailScreen.kt`, `ui/map/PinPickerScreen.kt`, `ui/components/PermissionGate.kt` | The long-lived event collector always calls the newest callback |
| Animation APIs | `AnimatedVisibility`: `ui/post/PostItemScreen.kt` (question field), `ui/detail/ItemDetailScreen.kt` ("Why this match"), `ui/home/HomeScreen.kt` (search progress, "Clear filters" chip). `Crossfade`: `ui/home/HomeScreen.kt` (loading/empty/error/list). `animateFloatAsState`: `ui/components/MatchScoreBar.kt`. `animateContentSize`: `ui/components/ItemCard.kt`. FAB expand/collapse: `ui/home/HomeScreen.kt` | Switch Lost→Found on Post; expand a match |
| Custom composable patterns | `ui/components/`: `ItemCard` (slot `trailing`), `StatusChip`, `MatchScoreBar`, `ZonePickerSheet` (previewed through its `ZoneList` content), `StateViews.kt` (`EmptyState`, `ErrorState`, `LoadingState`), `PermissionGate` (content lambda receives a "request" callback), `PasswordField`, `ClaimCard`. Each has a `@Preview`. | Open a file and its preview pane |
| State hoisting (stateless screens) | Every `ui/*/XxxScreen.kt` takes state + callbacks; `XxxRoute` owns the ViewModel | `LoginScreen` vs `LoginRoute` |
| UI performance | `derivedStateOf` (FAB) and `key`/`contentType` in `LazyColumn` (`ui/home/HomeScreen.kt`, `ui/myposts/MyPostsScreen.kt`, `ui/claims/ClaimsScreen.kt`); `@Immutable` UI state classes; `collectAsStateWithLifecycle`; text fields read a separate `StateFlow` so typing never waits for `combine` (`HomeViewModel.query`, `PostItemViewModel.form`). Compose compiler reports: `./gradlew assembleDebug -PcomposeReports=true` (see `app/build.gradle.kts`) | All 100 restartable composables are skippable (`docs/HANDOFF.md`, Phase 7) |
| Responsive UI | `ui/navigation/TopLevelDestination.kt` (`navigationSuiteTypeFor`: bar under 600 dp, rail from 600 dp), `ui/home/HomeScreen.kt` (`isTwoPaneWidth`: list + detail from 840 dp), `ui/auth/AuthFormLayout.kt` (max width, scrolls in landscape). Tests: `NavigationSuiteTypeTest`, `HomeLayoutTest` | Rotate the phone; `adb shell wm size 2560x1600` for a tablet |
| Navigation | `ui/navigation/Routes.kt` (type-safe `@Serializable` routes), `MainNavHost.kt`, `AuthNavHost.kt`, `MatchItRoot.kt` (signed in → main graph, else auth graph) | Log out: the auth graph replaces the main one |

## Unit II: Coroutines and reactive programming

| Topic | Where | What to show |
|---|---|---|
| Coroutine basics, `launch` / `async` | `viewModelScope.launch` in every ViewModel; `data/repository/AuthRepository.kt` (`externalScope.async { … }.await()` so a sign-in survives its screen closing) | |
| Scopes and context | `di/AppContainer.kt` (`applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + handler)`), `viewModelScope`, `rememberCoroutineScope` (`ui/components/ZonePickerSheet.kt`, `ui/map/PinPickerScreen.kt`) | Why sync uses the app scope, not a ViewModel's |
| Dispatchers | `Dispatchers.Default` for CPU work: `ml/TextEmbedderHelper.kt`, `data/repository/MatchRepository.kt`, `data/photo/PhotoStore.kt` (compression). `Dispatchers.IO` for blocking I/O: `location/GeocoderClient.kt` (pre-33 geocoder), `data/repository/ZoneRepository.kt` (reading the JSON asset) | |
| Structured concurrency | `data/sync/SyncManager.kt` (`runSession`: three children in one `coroutineScope`, cancelled together by `collectLatest`) | Log out → Logcat "Sync session stopped" |
| Suspend functions | Every DAO write, `LocationClient.currentLocation`, `TextEmbedderHelper.embed`, repository methods | |
| Cancellation | `CancellationException` is always rethrown before a general `catch` (`ui/post/PostItemViewModel.kt`, `ui/home/HomeViewModel.kt`, `data/sync/SyncManager.kt`); `mapLatest` cancels an outdated search | |
| Timeouts | `withTimeoutOrNull`: `location/LocationClient.kt` (10 s fix), `data/sync/SyncManager.kt`, `data/repository/PhotoRepository.kt`, `data/repository/AuthRepository.kt` | Location off → "couldn't get your location" |
| Exception handling | `CoroutineExceptionHandler` in `di/AppContainer.kt`; `.catch { }` on Flows (`HomeViewModel.feed`, `PostItemViewModel.uiState`); `SyncManager.tryRemote` (one failed row doesn't stop the rest) | |
| Flow | Room DAOs return `Flow` (`data/local/dao/`); `callbackFlow` wraps callbacks: `data/sync/ConnectivityObserver.kt`, `data/repository/AuthRepository.kt` (`AuthStateListener`), `location/LocationClient.kt` (`locationUpdates`), `data/remote/ItemRemoteDataSource.kt` / `ClaimRemoteDataSource.kt` (snapshot listeners), each removing its listener in `awaitClose` | |
| StateFlow | Every ViewModel's `uiState` (`stateIn(viewModelScope, WhileSubscribed(5_000), …)`); `AuthRepository.authState` | |
| SharedFlow | One-shot events: `PostItemViewModel.events`, `HomeViewModel.messages`, `SyncManager.events` (new-claim snackbar) | |
| Flow operators | `ui/home/HomeViewModel.kt`: `debounce(300)` → `distinctUntilChanged()` → `mapLatest`, `combine`, `flatMapLatest` (tab switch), `onStart`, `catch`, `stateIn`. `data/sync/SyncManager.kt`: `combine` + `debounce(500)` + `filter` + `collectLatest` | Type in the Home search box |
| Coroutines with Compose | `collectAsStateWithLifecycle`, `LaunchedEffect` collecting `SharedFlow`s, `rememberCoroutineScope` to animate a sheet closed before reporting the choice (`ZonePickerSheet`) | |
| Testing coroutines | `app/src/test/…/ui/MainDispatcherRule.kt` (`StandardTestDispatcher` as Main), `HomeViewModelTest` (debounce checked with virtual time: `advanceTimeBy(299)` vs `advanceTimeBy(2)`), `PostItemViewModelTest`; Turbine in `androidTest/…/dao/ItemDaoTest.kt` | `./gradlew testDebugUnitTest` |

## Unit III: Architecture

| Topic | Where | What to show |
|---|---|---|
| MVVM | `ui/*/XxxViewModel.kt` + `XxxScreen.kt`; `docs/ARCHITECTURE.md` §1 | |
| ViewModel + factory (manual DI) | `viewModelFactory { initializer { … } }` in each ViewModel's companion; `ui/util/ViewModelFactoryExt.kt` (`appContainer()`); `di/AppContainer.kt`; `MatchItApp.kt` | No Hilt/Koin/Dagger |
| Lifecycle-aware components | `collectAsStateWithLifecycle` (stops collecting in the background); `ProcessLifecycleOwner` in `data/sync/SyncManager.kt` / `di/AppContainer.kt` (listeners only while in the foreground); `LifecycleEventObserver` in `ui/map/MapScreen.kt` | |
| State management, UDF | One immutable `UiState` per screen, built with `combine`; events up via callbacks or a sealed `PostItemAction` | |
| State hoisting | Stateless `XxxScreen`s; UI-only state with `rememberSaveable` (dialog open, selected pane) | |
| `SavedStateHandle` | `ui/post/PostItemViewModel.kt` (whole draft survives process death), `ui/home/HomeViewModel.kt` (tab + query), `ui/map/PinPickerViewModel.kt`, `ui/navigation/MainNavHost.kt` (pin result returned via the previous entry's handle). Tests: `PostItemViewModelTest.draft_survivesProcessDeath`, `HomeViewModelTest.tabAndQuery_areRestoredFromSavedState` | Fill the Post form, `adb shell am kill com.matchitcampus.app` from the background, return |
| Repository pattern | `data/repository/` (Item, Claim, Zone, Auth, Match, Photo) | |
| Single source of truth | The UI only observes Room; Firestore → `SyncManager` → Room → UI (`docs/ARCHITECTURE.md` §2) | Airplane mode: the feed still works |
| UI state vs business state | `HomeUiState` / `PostItemUiState` (what to draw: loading, visible errors) vs `Item` / `Claim` in Room (the data itself). `FeedFilters` is UI state that's deliberately not persisted | |

## Unit IV: Persistence

| Topic | Where | What to show |
|---|---|---|
| Room architecture | `data/local/AppDatabase.kt`, schema export to `app/schemas/` (Room Gradle plugin in `app/build.gradle.kts`) | |
| Entities | `data/local/entity/` (indices on type, status, zoneId, ownerId, updatedAt) | |
| DAOs | `data/local/dao/` (`Flow` for reads, `suspend` + `@Upsert` for writes, targeted `UPDATE` queries) | |
| Relationships | `data/local/relation/ItemWithZone.kt`, `ClaimWithItems.kt` (`@Embedded` + `@Relation`) | |
| Type converters | `data/local/Converters.kt` (enums by name, `FloatArray` ↔ little-endian BLOB). Test: `ConvertersTest` | |
| Migration | `data/local/Migrations.kt` (`MIGRATION_1_2`: `ALTER TABLE items ADD COLUMN color TEXT`), `app/schemas/…/1.json` and `2.json`. Test: `androidTest/…/data/local/MigrationTest.kt` (`MigrationTestHelper`) | |
| Room with Flow | `ItemDao.observeFeed`, `MatchDao.observeLiveMatches`; DAO Flow tests with Turbine (`ItemDaoTest`, `ClaimDaoTest`) | Post on one phone; the other updates live |
| Transactions | `database.withTransaction` in `data/repository/ClaimRepository.kt` (`acceptClaim`) and `data/sync/SyncManager.kt` | |
| DataStore Preferences | `data/prefs/SyncPreferences.kt` (last item sync time, photo upload queue) | |
| Data synchronisation | `data/sync/SyncManager.kt`, `data/sync/SyncMerge.kt` (last-write-wins, unit-tested), `data/remote/` (DTOs + mappers), `firebase/firestore.rules` | Debug tools → Force sync; Logcat `tag:MatchIt/SyncManager` |
| Offline-first | `PENDING_UPLOAD` / `PENDING_DELETE` rows pushed when `ConnectivityObserver` reports the network is back; memory-only Firestore cache (`di/AppContainer.kt`) | Post in airplane mode, turn it off, watch it upload |

## Unit V: Location

| Topic | Where | What to show |
|---|---|---|
| Runtime permissions | `ui/components/PermissionGate.kt` (`rememberLauncherForActivityResult(RequestMultiplePermissions)`, rationale `AlertDialog`, "Open settings" after a permanent denial, approximate-only handled); manifest: `app/src/main/AndroidManifest.xml` | Deny twice, then use "Open settings" |
| Fused Location Provider | `location/LocationClient.kt` (`getCurrentLocation`, high or balanced accuracy, with a timeout) | Post → "Use my location" |
| Location updates | `LocationClient.locationUpdates()` (`callbackFlow`, removed in `awaitClose`), started/stopped by `DisposableEffect` in `ui/map/MapScreen.kt` | Map tab: the blue dot follows the emulator's route |
| Geocoding / reverse geocoding | `location/GeocoderClient.kt` (listener API on 33+, `Dispatchers.IO` below; forward search in the pin picker) | Post → "Use my location" shows an address; Pin picker → search |
| Maps in Compose, markers, customisation | `ui/map/MapScreen.kt` (MapLibre Compose, OpenFreeMap liberty style, Lost/Found `CircleLayer`s from a GeoJSON source, zone `FillLayer`/`LineLayer` polygons, legend, attribution), `ui/map/ItemMiniMap.kt`, `ui/map/PinPickerScreen.kt`, `location/MapGeoJson.kt`. **Substitution:** MapLibre Compose stands in for Google Maps Compose, because Google Maps needs an API key tied to a billing account and this project must cost nothing | Map tab |
| Location-aware features | `location/ZoneResolver.kt` (suggests the zone you're in), "Near me" sort (`ui/home/FeedFilters.kt` `FeedLogic`, `location/GeoUtils.kt` haversine), location score in matching (`domain/matching/MatchScorer.kt`) | Home → "Near me" |
| Location + local data | Zones are seeded into Room from `app/src/main/assets/campus_zones.json`; Zone Capture (`ui/debug/ZoneCaptureScreen.kt`) writes real coordinates to Room and exports JSON | Profile → Debug tools → Zone Capture |
| Tests | `GeoUtilsTest`, `ZoneResolverTest`, `ItemPositionsTest`, `MapGeoJsonTest` | |

## Unit VI: Quality, debugging and collaboration

| Topic | Where | What to show |
|---|---|---|
| JUnit unit tests | `app/src/test/…`: `MatchScorerTest`, `VectorMathTest`, `KeywordSimilarityTest`, `TextNormalizerTest`, `SearchScorerTest`, `GeoUtilsTest`, `ZoneResolverTest`, `ConvertersTest`, `SyncMergeTest`, `RemoteMappersTest`, `PostItemValidatorTest`, `AuthValidatorTest`, `FeedLogicTest`, **`HomeViewModelTest`**, **`PostItemViewModelTest`** and more | `./gradlew testDebugUnitTest` |
| Instrumented tests | `app/src/androidTest/…`: DAO tests (in-memory Room), repository tests, `MigrationTest`, `TextEmbedderHelperTest` (real model: "lost black JBL earbuds case" is closer to "found black earphone case" than to "found steel water bottle") | `./gradlew connectedDebugAndroidTest` |
| Compose UI tests | `androidTest/…/ui/auth/LoginScreenTest.kt` (errors on empty fields), `ui/post/PostItemScreenTest.kt` (Post disabled until valid; question only for Found), `ui/home/HomeScreenTest.kt` (tabs change the list). Test tags: `AuthTestTags`, `PostItemTestTags`, `HomeTestTags` | |
| Logcat | A `TAG = "MatchIt/<Class>"` in every class that logs; every `catch` logs the exception. Guide: `docs/DEBUGGING.md` | Filter `tag:MatchIt` |
| Debugger | Breakpoints in `MatchScorer.score` and `SyncManager.pushPending` (`docs/DEBUGGING.md`) | |
| Exception and crash analysis | Profile → Debug tools → "Throw test exception" (`ui/debug/DebugToolsViewModel.kt`, `DebugTestException`); reading the `FATAL EXCEPTION` trace in `docs/DEBUGGING.md` | |
| Database inspection | App Inspection → Database Inspector (`docs/DEBUGGING.md`) | |
| Git: branching, merging, PRs | Phase 1 was a feature branch merged by PR #1; later phases on `main` (`docs/HANDOFF.md` §3); `docs/GIT_WORKFLOW.md` | `git log --graph --oneline` |
| Conflict resolution | Guided exercise in `docs/GIT_WORKFLOW.md` (done by hand, Android Studio merge tool) | |
| Collaborative workflow | Two developers alternating laptops, `docs/HANDOFF.md` as the shared memory, small conventional commits | |
