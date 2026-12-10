# NoFluffGym

A fast, offline-first Android gym tracker built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, and **Google Nearby Connections** for direct peer-to-peer Wi-Fi / Wi-Fi Direct syncing across devices.

No accounts. No subscriptions. No bloat. Just start a workout, log your sets, time your rest, and watch your progress climb.

## Live Landing Page & Downloads

- **Landing Page & Interactive Prototype:** [https://alseambusher.github.io/NoFluffGym/](https://alseambusher.github.io/NoFluffGym/)
- **Releases & APKs:** [GitHub Releases](https://github.com/alseambusher/NoFluffGym/releases) ([Android APK](https://github.com/alseambusher/NoFluffGym/releases/latest/download/NoFluffGym-android.apk) · [Wear OS APK](https://github.com/alseambusher/NoFluffGym/releases/latest/download/NoFluffGym-wear.apk))

GitHub Pages serves the self-contained landing page from `docs/index.html` on the `main` branch (Settings → Pages → Deploy from a branch → `main` / `/docs`). To update the site, edit `docs/index.html` and push to `main`. The `docs/.nojekyll` file keeps the HTML served as-is without Jekyll processing.

---

## Features

- **Activity (Grouped Workout History)** — Tap **Start Workout** to begin a session and **Stop** when you finish. Every Start → Stop cycle is automatically grouped into a session card showing duration, exercises, logged sets, and total volume.
- **Exercises & Custom Catalog** — Browse pre-loaded gym exercises, filter by muscle group, search, or **add new custom exercises** (with muscle group and optional default rest timer).
- **Quick Set Logging + Optional Rest Timer** — Log weight and count (reps) with quick steppers and optionally start a drift-free rest countdown timer (`30s`, `60s`, `90s`, `120s`, or custom) with a foreground notification, `+15s`, pause, and skip controls.
- **Progress Graphs** — Pick any exercise to chart **Max Weight**, **Estimated 1RM**, **Session Volume**, or **Max Reps** over time, alongside Personal Records and recent session breakdowns.
- **Adaptive Phone & Tablet Landscape UI** — Automatically adapts from a bottom `NavigationBar` + sheets on phones to a left `NavigationRail` + two-pane split layouts on landscape tablets and foldables.
- **Device-to-Device Wi-Fi Sync (Nearby Connections)** — Sync workouts, custom exercises, and edits directly between your phone and tablet over Wi-Fi LAN (with automatic Wi-Fi Direct / Bluetooth fallback) using conflict-free UUID delta merging and 6-digit pairing verification.
- **Wear OS Companion & Standalone Watch App (`:wear`)** — Start/stop workouts, pick exercises with rotary scrolling, log sets with quick steppers, run a full-circle rest timer with wrist haptic buzz + auto-reopen of your previous exercise, and sync automatically with your phone via the **Wearable Data Layer API**.

---

## UI Mockups

### Phone (Compact Portrait)

| Activity (Start/Stop History) | Exercises & Log Set + Timer | Add Custom Exercise |
| :---: | :---: | :---: |
| ![Activity History](docs/mockups/01-activity-phone.png) | ![Log Set with Timer](docs/mockups/02-log-set-timer-phone.png) | ![Add Custom Exercise](docs/mockups/03-add-exercise-phone.png) |

| Active Session & Rest Timer | Progress Graph & PRs |
| :---: | :---: |
| ![Live Session and Rest Timer](docs/mockups/04-live-timer-phone.png) | ![Progress Graph](docs/mockups/05-progress-phone.png) |

### Tablet Landscape (Expanded Two-Pane)

**Exercises — Side-by-side catalog & inline set logger (`NavigationRail` + two-pane):**

![Tablet Landscape Exercises](docs/mockups/06-tablet-exercises.png)

**Progress — Exercise list with PR badges & wide progress chart:**

![Tablet Landscape Progress](docs/mockups/07-tablet-progress.png)

### Wear OS Watch (Round Standalone + Phone Sync)

| Home (Start / Live) | Rotary Exercise Picker | Quick Set Logger | Circular Rest Timer |
| :---: | :---: | :---: | :---: |
| ![Wear Home](docs/mockups/08-wear-home.png) | ![Wear Exercises](docs/mockups/09-wear-exercises.png) | ![Wear Log Set](docs/mockups/10-wear-log-set.png) | ![Wear Rest Timer](docs/mockups/11-wear-rest-timer.png) |

---

## Architecture & Tech Stack

| Layer | Technology |
|---|---|
| **UI** | Jetpack Compose + Material 3 + `WindowSizeClass` adaptive two-pane layouts |
| **Database** | Room (SQLite) with UUID primary keys, `updatedAt` timestamps, and soft-delete tombstones |
| **Preferences** | Jetpack DataStore (`lb` / `kg` unit preference, default rest timer, device ID) |
| **Rest Timer** | Monotonic `SystemClock.elapsedRealtime()` manager + `ForegroundService` countdown notification |
| **Sync** | Google Play Services Nearby Connections (`P2P_POINT_TO_POINT`) + JSON delta Last-Write-Wins merge |
| **Serialization** | `kotlinx.serialization` JSON |

### Package Layout

```text
app/src/main/java/com/nofluffgym/
├── NoFluffGymApp.kt                 # Application + AppContainer (manual DI)
├── MainActivity.kt                  # Single-Activity Compose host + WindowSizeClass
├── data/
│   ├── local/
│   │   ├── NoFluffGymDatabase.kt    # Room DB + initial starter exercises
│   │   ├── entity/                  # ExerciseEntity, WorkoutSessionEntity, SetLogEntity, SyncPeerEntity
│   │   └── dao/                     # ExerciseDao, WorkoutSessionDao, SetLogDao, SyncPeerDao
│   ├── preferences/
│   │   └── UserPreferencesStore.kt  # Weight unit (lb/kg), default timer, local device identity
│   └── repository/
│       └── GymRepository.kt         # Reactive Flow queries, stats, progress calculations & mutations
├── timer/
│   ├── RestTimerManager.kt          # Drift-free StateFlow timer controller
│   └── RestTimerService.kt          # ForegroundService with countdown notification & completion alert
├── sync/
│   ├── SyncModels.kt                # Serializable delta payloads & peer state models
│   ├── SyncMergeEngine.kt           # Conflict-free LWW merge + exercise name deduplication
│   └── NearbySyncManager.kt         # Nearby Connections advertising, discovery, auth & sync transfer
└── ui/
    ├── theme/                       # Material 3 Dark/Light theme
    ├── components/                  # ActiveWorkoutBar, RestTimerBar, Stepper, SyncSheet, SettingsDialog
    ├── activity/                    # ActivityScreen (Phone & Tablet two-pane)
    ├── exercises/                   # ExercisesScreen, LogSetPanel/Sheet, NewExercisePanel/Sheet
    ├── progress/                    # ProgressScreen, ProgressLineChart (Compose Canvas)
    └── NoFluffGymRoot.kt            # Adaptive NavigationBar / NavigationRail root + MainViewModel
```

---

## Building & Testing

### Prerequisites
- **JDK 17+**
- **Android SDK** (`compileSdk = 35`, `minSdk = 26`) with `ANDROID_HOME` configured (or opened in Android Studio)

### Commands

```bash
# Run local JVM unit tests (repository, progress math, timer, Nearby sync merge engine)
./gradlew testDebugUnitTest

# Build Phone/Tablet debug APK and Wear OS debug APK
./gradlew :app:assembleDebug :wear:assembleDebug

# Install on a connected phone/tablet or Wear OS watch
./gradlew :app:installDebug
./gradlew :wear:installDebug
```
