# Gym Tracker

Offline-first native Android gym workout tracker built with Kotlin and Jetpack Compose (Material 3). Designed for fast, distraction-free logging at the gym with full data ownership on-device.

- **100% Local & Private:** Zero `INTERNET` permission, no accounts, no cloud sync, no ads or telemetry, and Android Auto Backup / D2D transfer explicitly disabled (`android:allowBackup="false"`).
- **Bilingual (Instant Switch):** Bahasa Indonesia (default) & English without app restart.
- **Android Support:** `minSdk 26` (Android 8.0) · `targetSdk 36` · `compileSdk 36`.

---

## Key Features

- **Personal Master Data:** Manage your own **Exercises** (`Weighted`, `Bodyweight`, `Duration`), custom **Categories** (A–Z or drag-and-drop custom order), and **Workout Plans** with snapshots & tombstones that protect historical sessions.
- **Active Workout Engine:**
  - Dynamic sets with Previous Performance lookup, valid `0 kg` weighted entries, per-set Bodyweight mode (`Reps Only`, `Added Weight`, `Assisted Weight`), and Duration sets.
  - Auto-saved draft recovery across process death / force-stop, Pause/Resume (Active Duration excludes pause time), and 1,000-char workout notes.
  - Timestamp-based **Rest Timer** (`30s`–`5m` + Custom) with visual progress bar, circular countdown sheet, `AlarmManager` exact-alarm check + inexact fallback, 4 notification channels, and `BOOT_COMPLETED` recovery.
- **History & Monthly Calendar:** Search/filter/sort workout history (Card or List view), Limited History Editing (date/time with `+1d` midnight crossing, notes, sets), 5-second Undo delete, and interactive Monday-first Monthly Calendar.
- **Dashboard & Progress Analytics:** Balanced 2×2 KPI Dashboard with weekly activity strip and a 4-tab Analytics suite (`Overall`, `Progress`, `Volume`, `Records`) powered by zero-dependency custom Compose Canvas charts and automatic 4-type Personal Record tracking (`Max Weight`, `Max Reps`, `Max Volume`, `Max Duration`).
- **Data Management:**
  - Portable `.gymbackup` v1 archives (ZIP + 10 JSON datasets + SHA-256 checksum), rolling 7-version verified automatic backups, and manual SAF backup.
  - Atomic Replace All Restore with pre-flight validation & temporary Safety Backup (preserving active drafts and settings).
  - Full & Selective Export to 6-file RFC 4180 **CSV ZIP** and 6-sheet streaming ECMA-376 **`.xlsx`**.
  - Two-stage `"RESET"` data wipe preserving preferences and external files.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language & UI | Kotlin `2.1.0`, Jetpack Compose (BOM `2025.01.00`), Material 3, bundled Inter font |
| Navigation & DI | Navigation Compose `2.8.5`, Hilt `2.54` |
| Persistence | Room SQLite `2.7.0` (`SCHEMA_VERSION = 1`, 12 entities, exported schema, no destructive migration), DataStore Preferences `1.1.2` |
| Background & Serialization | WorkManager `2.10.0`, `AlarmManager`, `kotlinx-serialization-json` `1.7.3` |
| Charts & Export | Custom Compose `drawWithCache` / Canvas charts, custom streaming OOXML `.xlsx` writer |
| Testing | JUnit 4, Coroutines Test, Multi-SDK Robolectric (API 26/31/33/34), Room Migration & Instrumented Tests (API 36) |

---

## Building & Testing

### Prerequisites
- JDK 17
- Android SDK (`compileSdk 36`) configured in `local.properties` (gitignored)

### Common Commands
```bash
# Build Debug & R8 Release APKs, run JVM/Robolectric tests, and run Debug + Release Lint
./gradlew assembleDebug assembleRelease testDebugUnitTest lintDebug lintRelease --no-daemon

# Build Android App Bundle (.aab)
./gradlew bundleRelease --no-daemon

# Run on-device / emulator instrumented tests (requires connected device or AVD)
./gradlew connectedDebugAndroidTest --no-daemon
```

### Release Signing
Release builds (`assembleRelease` / `bundleRelease`) use R8 minification & resource shrinking (`app/proguard-rules.pro`) and fall back cleanly to unsigned artifacts when signing credentials are absent. To sign locally without committing secrets:

1. Copy `keystore.properties.example` to `keystore.properties` (gitignored) and populate your keystore path, alias, and passwords — **or** export `GYMTRACKER_KEYSTORE_FILE`, `GYMTRACKER_KEYSTORE_PASSWORD`, `GYMTRACKER_KEY_ALIAS`, and `GYMTRACKER_KEY_PASSWORD`.
2. See [`docs/RELEASE_BUILD_AND_QA.md`](docs/RELEASE_BUILD_AND_QA.md) for full signing, R8 mapping archival, and Release Gate details.

---

## Project Documentation

- [`docs/GYM_TRACKER_PRD.md`](docs/GYM_TRACKER_PRD.md) — Product requirements & acceptance criteria
- [`docs/TECHNICAL_ARCHITECTURE.md`](docs/TECHNICAL_ARCHITECTURE.md) — Architecture, data model & schema contracts
- [`docs/RELEASE_BUILD_AND_QA.md`](docs/RELEASE_BUILD_AND_QA.md) — Release Gate matrix, QA verification & known limitations
- [`IMPLEMENTATION_STATUS.md`](IMPLEMENTATION_STATUS.md) — Milestone delivery log (M0–M8 + Post-MVP Polish)
- [`DECISIONS.md`](DECISIONS.md) — Engineering decision log (`ENG-01`–`ENG-44`)
