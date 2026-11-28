# MatchIt Campus

An Android lost & found app for Lovely Professional University (LPU), built for the course
**CSE226: Android App Deployment**.

Students post things they have **lost** or **found**. Every new post is compared with the posts
of the opposite kind, and the app lists the most likely matches using **on-device semantic text
matching**, so "black earphone case" finds "JBL earbuds cover" even though no word is shared.
Each post is tagged with a campus zone and, optionally, an exact pin on a map. The owner of a
lost item can **claim** a found item by answering the finder's verification question. The finder
accepts or rejects the claim, and both posts end up marked as returned.

- 100% Kotlin, Jetpack Compose and Material 3 (light/dark, dynamic colour on Android 12+)
- MVVM with a hand-written `AppContainer` (no DI framework), coroutines and Flow
- Room is the single source of truth, synced offline-first with Cloud Firestore
- MediaPipe Text Embedder with the Universal Sentence Encoder model, bundled in the APK
- Fused location, geocoding, and maps with MapLibre Compose + OpenFreeMap (no API key)
- Runs entirely on the free Firebase **Spark** plan (Auth + Firestore only)

## Documentation

| File | What it covers |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Layers, offline-first sync, matching, and who writes which document in the claims flow |
| [docs/SYLLABUS_MAPPING.md](docs/SYLLABUS_MAPPING.md) | Every CSE226 topic mapped to the files that demonstrate it |
| [docs/DEMO_SCRIPT.md](docs/DEMO_SCRIPT.md) | Step-by-step demo on one phone or two |
| [docs/DEBUGGING.md](docs/DEBUGGING.md) | Logcat filters, breakpoints, App Inspection, reading a crash |
| [docs/GIT_WORKFLOW.md](docs/GIT_WORKFLOW.md) | How the two of us work with Git, plus a conflict-resolution exercise |
| [docs/LEARNING_NOTES.md](docs/LEARNING_NOTES.md) | Concepts and likely viva questions, phase by phase |
| [docs/HANDOFF.md](docs/HANDOFF.md) | Current state, decisions, known issues and library versions |

## Setup

### 1. Tools

- Android Studio 2025.3 or newer (the project uses AGP 9.2 and Gradle 9.8; the wrapper downloads Gradle)
- JDK 17 or newer (Android Studio's bundled JDK works)
- Android SDK platform 37
- An emulator or phone running Android 8.0 (API 26) or newer

### 2. Firebase (free Spark plan)

The app needs your own Firebase project. Nothing in this repository costs money.

1. In the [Firebase console](https://console.firebase.google.com/), create a project. Keep it on the
   **Spark** plan. No billing account is needed.
2. **Authentication → Sign-in method:** enable **Email/Password**.
3. **Firestore Database:** create a database in production mode (we use `asia-south1`).
4. **Project settings → Your apps:** add an Android app with the package name
   `com.matchitcampus.app`, then download **`google-services.json`**.
5. Put that file in the **`app/`** folder (`app/google-services.json`). It's git-ignored on
   purpose, so every laptop needs its own copy. Without it the build fails at
   `processDebugGoogleServices`.
6. **Firestore → Rules:** replace the default rules with the contents of
   [`firebase/firestore.rules`](firebase/firestore.rules), then click **Publish**. Until you do,
   every sync is rejected with `PERMISSION_DENIED`.

Cloud Storage and Cloud Functions are **not** used (both need the paid Blaze plan). Photos are
stored as small compressed JPEG blobs in a separate Firestore collection instead.

### 3. Build and run

Open the project root in Android Studio and press **Run ▶**, or use the command line:

```bash
./gradlew assembleDebug                # build the debug APK
./gradlew installDebug                 # install it on the connected device/emulator
./gradlew testDebugUnitTest            # JVM unit tests (no device needed)
./gradlew connectedDebugAndroidTest    # Room, migration, real-model and Compose UI tests (needs a device)
```

On Windows, use `gradlew.bat` (or `.\gradlew` in PowerShell).

The MediaPipe model `app/src/main/assets/universal_sentence_encoder.tflite` is committed, so no
extra download is needed.

### 4. First use

1. Create two accounts (for example "Riya" and "Aman") on the Register screen.
2. Debug builds have **Profile → Debug tools**, which can seed demo data, capture real campus
   zone coordinates, force a sync, and throw a test exception. See
   [docs/DEMO_SCRIPT.md](docs/DEMO_SCRIPT.md).
3. Campus zones come from [`app/src/main/assets/campus_zones.json`](app/src/main/assets/campus_zones.json).
   Their coordinates are placeholders until someone walks the campus with **Zone Capture** and
   pastes the exported JSON back into that file. Zones are only read into the database on a
   fresh install, so reinstall (or clear app data) after editing the file.

## Project layout

```
app/src/main/java/com/matchitcampus/app/
├── MatchItApp.kt, di/AppContainer.kt   Application + manual dependency injection
├── data/        local (Room), remote (Firestore), sync, prefs (DataStore), photo, repository
├── domain/      model (plain Kotlin types) and matching (pure, JVM-tested scoring)
├── ml/          TextEmbedderHelper, the only class that uses MediaPipe
├── location/    fused location, geocoding, zones, haversine, map GeoJSON
└── ui/          one package per screen (XxxRoute + stateless XxxScreen + XxxViewModel),
                 plus components, navigation, theme and util
```

## Attribution

- **Map tiles:** [OpenFreeMap](https://openfreemap.org/), © [OpenMapTiles](https://openmaptiles.org/),
  data from [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors. The app shows
  "OpenFreeMap © OpenMapTiles Data from OpenStreetMap" on every map.
- **Map engine:** [MapLibre Native](https://maplibre.org/) and
  [MapLibre Compose](https://github.com/maplibre/maplibre-compose).
- **Text embeddings:** [MediaPipe Tasks](https://ai.google.dev/edge/mediapipe/solutions/text/text_embedder)
  with the Universal Sentence Encoder model from the MediaPipe Text Embedder model list.
- **Backend:** Firebase Authentication and Cloud Firestore.
- **Images:** [Coil](https://coil-kt.github.io/coil/) (Apache 2.0).

Campus names and locations are for a student project and aren't official LPU data.
