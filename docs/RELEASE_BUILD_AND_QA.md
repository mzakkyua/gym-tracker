# Release Build & QA Report — Gym Tracker MVP

**App:** Gym Tracker (`com.cycoel.gymtracker`)  
**Version:** `0.1.0` (`versionCode = 1`)  
**SDK Targets:** `minSdk = 26` (Android 8.0), `targetSdk = 36`, `compileSdk = 36`  
**Database Schema:** `GymTrackerDatabase` v1 (`app/schemas/com.cycoel.gymtracker.data.local.database.GymTrackerDatabase/1.json`, no destructive migration)  
**QA Date:** 2026-11-25

---

## 1. Release Gate Verification Matrix (PRD §9 & HANDOFF §7)

| Release Gate Criterion | Status | Evidence / Verification Coverage |
|---|---|---|
| Offline-only, zero account / backend / `INTERNET` permission | **PASS** | Merged debug & release manifests contain no `android.permission.INTERNET`; verified on-device via `GymTrackerInstrumentedTest.appContext_hasCorrectPackageName_andNoInternetPermission_andAutoBackupDisabled`. |
| Exercise / Category / Plan CRUD, normalized uniqueness, tombstone & snapshot integrity | **PASS** | `MasterDataRepositoryTest`, `MasterDataViewModelTest`, `WorkoutEngineIntegrationTest`, plus M2 & M8 emulator E2E smoke tests. |
| Plan snapshot protects active & historical sessions from master edits/deletes | **PASS** | `WorkoutEngineIntegrationTest`, `HistoryAndCalendarIntegrationTest`, `DataManagementIntegrationTest`. |
| Dynamic sets & all input modes (`WEIGHTED` incl. `0 kg`, `BODYWEIGHT` per-set `Reps Only` / `Added` / `Assisted`, `DURATION`) validated | **PASS** | `SetInputValidatorTest`, `WorkoutEngineIntegrationTest`. |
| Incomplete sets warned/ignored only after confirmation; zero-valid-set sessions blocked | **PASS** | `SetInputValidatorTest`, `WorkoutEngineIntegrationTest`, M3 & M8 E2E smoke tests. |
| Active Workout Draft survives process death & relaunch (`Resume` / `Discard`) | **PASS** | `WorkoutEngineIntegrationTest`, plus M8 E2E `am force-stop` → relaunch → `Lanjutkan latihan?` → `Lanjutkan` verified on API 36 emulator. |
| Pause freezes Active Duration & Rest Timer; unlocks bottom navigation | **PASS** | `WorkoutEngineIntegrationTest`, `RestTimerIntegrationTest`, M3 & M8 E2E smoke tests. |
| Timestamp-based Rest Timer with exact-alarm check, inexact fallback, 4 NotificationChannels, `POST_NOTIFICATIONS` API 33+ handling, and `BOOT_COMPLETED` recovery | **PASS** | `RestTimerIntegrationTest`, `ReleaseQaApiCompatibilityTest` (API 26, API 31 exact/inexact, API 33 notification grant/deny, `RestTimerBootReceiver.recoverAfterBoot`), `GymTrackerInstrumentedTest`, plus M8 API 36 live `POST_NOTIFICATIONS` grant flow. |
| History Limited Editing & 5-second Undo Delete recalculate stats & PRs | **PASS** | `HistoryAndCalendarIntegrationTest`, `PersonalRecordCalculatorTest`, `AnalyticsAndDashboardEngineTest`, M4 emulator smoke test (incl. force-stop during Undo window). |
| Volume & 4 PR types (`Max Weight`, `Max Reps`, `Max Volume`, `Max Duration`) match PRD rules | **PASS** | `PersonalRecordCalculatorTest`, `AnalyticsAndDashboardEngineTest`, verified 3 PRs created (`Max Weight`, `Max Reps`, `Max Volume`) for `80 kg × 8` in M8 E2E. |
| Dashboard, Calendar & Analytics display consistent reactive data | **PASS** | `AnalyticsAndDashboardEngineTest`, M5 & M8 E2E smoke tests (`640 kg` volume across Dashboard/History/Analytics). |
| Automatic Backup keeps max 7 verified versions; never deletes old backup or cancels workout on failure | **PASS** | `AutomaticBackupIntegrationTest`, `ReleaseQaScaleAndResilienceTest` (ENOSPC low-storage failure propagation), M6 & M8 E2E (2 verified `.gymbackup` files created automatically). |
| Invalid/corrupt/tampered/incompatible `.gymbackup` Restore leaves active DB untouched | **PASS** | `BackupCodecAndValidatorTest` (bad checksum, ZIP slip, zip-bomb, missing entry, unsupported schema version), `DataManagementIntegrationTest`. |
| Valid Restore is atomic Replace All with Safety Backup retained on failure/rollback and deleted on verified success; preserves Draft & Settings | **PASS** | `DataManagementIntegrationTest` (including simulated mid-transaction rollback and post-restore dangling FK sanitization in `FinalizeWorkoutSessionUseCase`). |
| Reset All Data requires 2 stages + exact `"RESET"`; clears all 12 tables + internal automatic backups + active timer/retry worker while preserving Settings & external files | **PASS** | `DataManagementIntegrationTest`, M6, M7 & M8 E2E smoke tests (verified all table counts `0` and Onboarding skipped on relaunch). |
| CSV ZIP (6 files) & streaming ECMA-376 `.xlsx` (6 sheets) preserve relations, units, and historical context | **PASS** | `ExportEngineTest`, `ReleaseQaScaleAndResilienceTest` (1,000 sessions / 10,000 sets), M6 emulator exported file verification. |
| No destructive Room migration; exported schema v1 verified on-device | **PASS** | `GymTrackerDatabase` omits `fallbackToDestructiveMigration()`; `GymTrackerMigrationInstrumentedTest.createDatabaseV1_succeeds` passed on API 36 emulator (`schemas/1.json`). |
| Android Auto Backup & D2D transfer explicitly disabled | **PASS** | `android:allowBackup="false"`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`, verified in `ReleaseQaApiCompatibilityTest` and `GymTrackerInstrumentedTest`. |
| Scale & Performance gate (1,000 sessions / 10,000 sets) | **PASS** | `ReleaseQaScaleAndResilienceTest` verified History filter, Dashboard aggregation, Analytics overall & exercise progress, PR rebuild, `.gymbackup` atomic write + SHA-256 verify + read, and CSV ZIP + streaming XLSX export on 1,000 sessions / 10,000 sets. |
| R8 Release minification, resource shrinking & lint clean | **PASS** | `assembleRelease`, `lintDebug`, and `lintRelease` succeeded with 0 errors (`app-release-unsigned.apk`: `2.7 MB`, R8 mapping generated cleanly with `app/proguard-rules.pro`). |

---

## 2. Executed Verification Commands & Results

1. **Full Build, Unit/Integration Tests, Bundle, and Lint (Debug + R8 Release):**
   ```bash
   ./gradlew assembleDebug assembleRelease bundleRelease testDebugUnitTest lintDebug lintRelease --no-daemon
   ```
   - **Result:** `BUILD SUCCESSFUL` (0 compiler warnings, 0 lint errors in both `lintDebug` and `lintRelease`).
   - **Unit & Robolectric Integration Tests:** **106/106 passed, 0 failed, 0 errors, 0 skipped** across **30 test suites** (including multi-SDK Robolectric API 26, API 31, API 33, API 34 compatibility tests, 1,000-session / 10,000-set scale benchmark, and ID/EN localization & structured validation tests).
   - **Artifacts Generated:**
     - Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (`20 MB`)
     - Release APK (R8 minified & resource-shrunk): `app/build/outputs/apk/release/app-release-unsigned.apk` (`2.7 MB`; automatically signed as `app-release.apk` when signing credentials are supplied)
     - Release Android App Bundle: `app/build/outputs/bundle/release/app-release.aab` (`6.0 MB`)
     - R8 Mapping File: `app/build/outputs/mapping/release/mapping.txt`

2. **On-Device Instrumented Tests (`gymtracker_api36_lite` AVD, Android 16 / API 36):**
   ```bash
   ./gradlew connectedDebugAndroidTest --no-daemon
   ```
   - **Result:** `BUILD SUCCESSFUL` — **3/3 passed, 0 failed, 0 errors, 0 skipped** (`1.743s`):
     - `GymTrackerInstrumentedTest.appContext_hasCorrectPackageName_andNoInternetPermission_andAutoBackupDisabled`
     - `GymTrackerInstrumentedTest.restTimerNotificationChannels_andBilingualResourcesWorkOnDevice`
     - `GymTrackerMigrationInstrumentedTest.createDatabaseV1_succeeds`

3. **End-to-End Full-Journey Regression Smoke Test (`gymtracker_api36_lite`, API 36, 720×1280):**
   - Verified 6/6 stages on clean install: Onboarding Skip (Bahasa Indonesia defaults) → Create Exercise & Plan → Start Workout, log `80 kg × 8`, Complete Set + Rest Timer auto-start + live Android 13+ `POST_NOTIFICATIONS` permission grant → Pause → `am force-stop` process kill → relaunch Draft Recovery (`Lanjutkan latihan?`) → Resume → Finish & explicit Save confirmation → verified SQLite rows (`1` session, `1` set, `3` PRs, `0` drafts) + `2` automatic `.gymbackup` files → Dashboard (`640 kg`), History, and Analytics rendering → 2-stage `"RESET"` clearing all 12 tables while preserving Settings and `onboardingCompleted = true`.

---

## 3. Release Build & Signing Instructions

Release builds use R8 code shrinking (`isMinifyEnabled = true`), resource shrinking (`isShrinkResources = true`), and keep rules in `app/proguard-rules.pro` (covering Hilt entry points, Room entities, domain enums used by `TypeConverters`/DataStore/BackupValidator, `kotlinx-serialization-json` backup DTOs, `AutoBackupRetryWorker`, and Alarm/Boot receivers).

### Build Unsigned Release Artifacts Locally
```bash
# Release APK (unsigned)
./gradlew assembleRelease --no-daemon

# Android App Bundle for Google Play (unsigned)
./gradlew bundleRelease --no-daemon
```

### Signing for Distribution (Do NOT Commit Keystores or Passwords)
1. Generate an upload keystore outside the Git repository (e.g., `~/.android-keys/gymtracker-release.jks`):
   ```bash
   keytool -genkeypair -v \
     -keystore ~/.android-keys/gymtracker-release.jks \
     -keyalg RSA -keysize 2048 -validity 10000 \
     -alias gymtracker-upload
   ```
2. Copy `keystore.properties.example` to `keystore.properties` (gitignored) in the repository root and fill in your local paths/passwords, **or** export environment variables (`GYMTRACKER_KEYSTORE_FILE`, `GYMTRACKER_KEYSTORE_PASSWORD`, `GYMTRACKER_KEY_ALIAS`, `GYMTRACKER_KEY_PASSWORD`). `app/build.gradle.kts` automatically activates the `release` `signingConfig` when all four values are present and the keystore file exists, and falls back cleanly to unsigned artifacts otherwise. You can also sign an unsigned APK post-build with `apksigner`:
   ```bash
   # Example APK signing with Android Build Tools apksigner
   apksigner sign \
     --ks ~/.android-keys/gymtracker-release.jks \
     --ks-key-alias gymtracker-upload \
     --out app-release-signed.apk \
     app/build/outputs/apk/release/app-release-unsigned.apk
   apksigner verify --verbose app-release-signed.apk
   ```
3. **Archive the R8 mapping file** (`app/build/outputs/mapping/release/mapping.txt`) for every released `versionCode` (upload it alongside the `.aab` to Google Play Console so stack traces can be deobfuscated).
4. Before publishing to Google Play, update `versionCode`, `versionName`, final app icon/store assets, and review the `SCHEDULE_EXACT_ALARM` Play Console declaration (PRD §10.1).

---

## 4. Known Limitations & Operational Notes

1. **OS Force Stop Cancels Background Rest Timer Alarms (PRD §5.6, §10.2):**
   - Swiping the app from Recent Apps or placing it in the background preserves scheduled `AlarmManager` Rest Timer alerts. However, explicitly pressing **Force Stop** in Android Settings puts the app into the Android stopped state, cancelling scheduled alarms and preventing `BOOT_COMPLETED` receivers from firing until the user next opens the app. This limitation is disclosed in Rest Timer Settings and About.
2. **OEM Battery Optimization & Doze Mode (PRD §10.3):**
   - On Android 12+ (API 31+), if the user denies `SCHEDULE_EXACT_ALARM`, the app gracefully falls back to inexact alarms (`AlarmManager.setAndAllowWhileIdle`). Aggressive OEM battery managers (e.g., Xiaomi MIUI/HyperOS, Samsung Sleeping Apps, Oppo/Vivo background limits) may delay inexact or background notifications unless the user exempts the app. Physical multi-OEM device testing is recommended prior to public Play Store rollout.
3. **Unencrypted `.gymbackup` & Export Files (PRD §5.14, §10.4):**
   - `.gymbackup` archives, CSV ZIPs, and `.xlsx` exports are intentionally unencrypted for portability and inspection. Users are warned in Data Management and About to store exported backups securely.
4. **Android Auto Backup & Device-to-Device (D2D) Transfer Disabled by Design (PRD §5.14, §10.5):**
   - `android:allowBackup="false"`, `res/xml/backup_rules.xml`, and `res/xml/data_extraction_rules.xml` explicitly exclude Room databases, DataStore preferences, and internal backups from Android cloud backup and D2D transfer. Users migrate data via in-app Manual Backup & Restore.
5. **Emulator API Level Coverage in Local Environment:**
   - Only the Android 16 (API 36) AVD system image (`gymtracker_api36_lite`) was available in the local SDK environment; therefore on-device instrumented and E2E tests ran on API 36, while API 26, API 31, API 33, and API 34 platform behaviors (exact alarms, `POST_NOTIFICATIONS`, NotificationChannels, localization, Room SQLite) were verified via Robolectric multi-SDK unit/integration tests (`ReleaseQaApiCompatibilityTest`). Physical device spot-checks on Android 8–14 remain recommended before store release.
6. **Play Store Metadata & Upload Keystore (PRD §11):**
   - Package ID (`com.cycoel.gymtracker`), version (`0.1.0`, `versionCode = 1`), final vector adaptive launcher icon + Android 13+ monochrome themed icon, and conditional Gradle release signing config are in place; actual upload keystore generation and Play Store listing assets remain outside Git pending distribution sign-off.
