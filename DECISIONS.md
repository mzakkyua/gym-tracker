# Architectural & Implementation Decisions — Gym Tracker

This log records confirmed product decisions and engineering implementation choices made during development (per `docs/CODING_AGENT_HANDOFF.md` §2).

---

## Confirmed Product Owner Decisions

| ID | Date | Decision | Source |
|---|---|---|---|
| PO-01 | 2026-11-22 | App Name: **Gym Tracker** | User confirmation |
| PO-02 | 2026-11-22 | Package ID / Application ID: `com.cycoel.gymtracker` | User confirmation |
| PO-03 | 2026-11-22 | `minSdk = 26` (Android 8.0 Oreo) | `docs/GYM_TRACKER_PRD.md` §11 |
| PO-04 | 2026-11-22 | Local-first, single-user, offline-only; no `INTERNET` permission | `docs/GYM_TRACKER_PRD.md` §6, §11 |
| PO-05 | 2026-11-22 | Android Auto Backup & device-to-device transfer explicitly disabled | `docs/GYM_TRACKER_PRD.md` §6, `docs/TECHNICAL_ARCHITECTURE.md` §11 |

---

## Engineering Decisions (Milestone 0)

| ID | Date | Decision | Rationale |
|---|---|---|---|
| ENG-01 | 2026-11-23 | Single-module app (`:app`), Kotlin + Jetpack Compose + Material 3 + Room + Hilt + KSP + Navigation Compose | Matches `docs/TECHNICAL_ARCHITECTURE.md` §1 & §13; simplest maintainable setup for MVP. |
| ENG-02 | 2026-11-23 | AGP `8.9.1`, Gradle `8.11.1`, Kotlin `2.1.0`, KSP `2.1.0-1.0.29`, Room `2.7.0`, Hilt `2.54`, Compose BOM `2025.01.00`, JVM 17 | AGP `8.9.1` is the minimum stable AGP officially supporting `compileSdk = 36` / `targetSdk = 36`; Hilt `2.54` supports Kotlin 2.1.0 metadata; AGP 8.x & Room 2.7.0 require JDK 17+. |
| ENG-03 | 2026-11-23 | Adaptive vector launcher icon (`mipmap-anydpi-v26`) using primary color `#2F5BEA` | `minSdk = 26` guarantees native adaptive icon support on all target devices without legacy PNG density duplication. Final artwork deferred to pre-release polish. |
| ENG-04 | 2026-11-23 | `FontFamily.SansSerif` fallback in `Type.kt` until Inter `.ttf` font files are bundled | Keeps M0 self-contained and offline-buildable without unverified binary font downloads; exact type scale from `docs/design/TOKENS.md` is already configured. |
| ENG-05 | 2026-11-23 | Chart library and XLSX library deferred to technical spikes before Milestone 5 & 6 | Explicitly required by `docs/GYM_TRACKER_PRD.md` §10 and `docs/TECHNICAL_ARCHITECTURE.md` §13. |

---

## Engineering Decisions (Milestone 1)

| ID | Date | Decision | Rationale |
|---|---|---|---|
| ENG-06 | 2026-11-24 | Nullable `reserved_normalized_name` column with SQLite `UNIQUE` index on `exercises` | Enforces PRD §5.1 & TA §4.1 at the database level: active, archived, and plan-referenced deleted tombstones reserve their normalized name, while releasing `reserved_normalized_name = NULL` lets a new Exercise with a new UUID reuse the name without corrupting old tombstones or history snapshots. |
| ENG-07 | 2026-11-24 | Normalized 3-table singleton schema (`active_workout_draft` PK=`1`, `active_draft_exercises`, `active_draft_sets`) without FK links to master Plan/Exercise | Enforces the single-draft invariant at the SQLite level, keeps draft snapshots immune to master mutations, and avoids adding a JSON serialization dependency in M1. |
| ENG-08 | 2026-11-24 | Canonical integer-milligram weights stored as `Long` (`weight_mg`) and canonical PR values as `Long` (`value_canonical`) | Prevents 32-bit integer overflow (e.g., high weights or `weightMg * reps` volume aggregates) and avoids floating-point conversion drift (PRD §5.5; TA §6). |
| ENG-09 | 2026-11-24 | Single canonical `AppTheme` enum in `domain.model.UserPreferences` shared by DataStore and Compose theme | Eliminates duplicate theme enums between `core.ui.theme` and `domain.model` ahead of Milestone 7. |
| ENG-10 | 2026-11-24 | Robolectric `4.14.1` (`@Config(sdk = [34])`) + `room-testing` + `coroutines-test` as `testImplementation`-only dependencies | Enables real SQLite Room integration tests and schema validation inside JVM `testDebugUnitTest` on JDK 17 with zero production APK impact, alongside `androidTest` `MigrationTestHelper` for on-device runs. |

---

## Engineering Decisions (Milestone 2)

| ID | Date | Decision | Rationale |
|---|---|---|---|
| ENG-11 | 2026-11-24 | Workout tab hub hosts 3 sub-tabs (`Plans`, `Exercises`, `Categories`) matching `docs/design/1 · Dashboard & Master Data.png`, with `PlanBuilderScreen` on dedicated full-screen routes (`plan_builder` / `plan_builder/{planId}`) hiding the bottom navigation bar | Aligns directly with PRD §4 & design mockup while keeping bottom CTA uncluttered during plan editing. |
| ENG-12 | 2026-11-24 | Active Plan cards expose `Edit Plan` (and overflow Edit/Archive/Delete) in M2 rather than a non-functional `Start Workout` button | Prevents dead buttons during M2 while preserving M2 scope boundaries; `Start Workout` primary CTA will be added in Milestone 3. |
| ENG-13 | 2026-11-24 | Lightweight custom `VerticalDragReorderState` (`pointerInput` drag on handle + accessible Move Up / Move Down buttons) instead of adding a third-party drag-drop library | Keeps production dependencies minimal while providing genuine functional drag-and-drop and TalkBack-accessible reordering for both Categories and Plan Builder. |
| ENG-14 | 2026-11-24 | Added explicit `androidx-lifecycle-runtime-compose` (`2.8.7`) dependency for `collectAsStateWithLifecycle()` | Matches `docs/TECHNICAL_ARCHITECTURE.md` §13 (`Lifecycle ViewModel + runtime compose`) for lifecycle-aware Compose state collection. |

---

## Engineering Decisions (Milestone 3)

| ID | Date | Decision | Rationale |
|---|---|---|---|
| ENG-15 | 2026-11-24 | Pure domain `WorkoutSessionEngine`, `SetInputValidator`, `WorkoutCalculations`, and `PersonalRecordCalculator` paired with atomic `FinalizeWorkoutSessionUseCase` | Keeps all set validation, volume/duration math, PR tie-breaking, and session state rules testable outside Composables/Android framework; atomic Room transaction persists `WorkoutSession`, updates `PersonalRecordProjection`, and clears `ActiveWorkoutDraft` together while preventing double-save. |
| ENG-16 | 2026-11-24 | Timestamp-based Active Duration & Rest Timer with lifecycle-scoped UI ticker, `AlarmManagerRestTimerScheduler` (`setExactAndAllowWhileIdle` with `canScheduleExactAlarms()` + `setAndAllowWhileIdle` fallback), and `RestTimerBootReceiver` | Follows PRD §5.6 & TA §7: UI countdown is derived display only, no permanent foreground service or WorkManager second ticker is used, alarms survive background/swipe-away and attempt reboot restoration, and Force Stop limitation is explicitly respected. |
| ENG-17 | 2026-11-24 | Four Android 8+ NotificationChannels (`audio_vibrate`, `audio_only`, `vibrate_only`, `silent`) initialized in `GymTrackerApplication.onCreate()` alongside API 33+ `POST_NOTIFICATIONS` permission check | Enables independent Audio, Visual, and Vibration alert combinations (PRD §5.6) on `minSdk = 26` where channel sound/vibration behavior is immutable after creation. |
| ENG-18 | 2026-11-24 | Top-level `AppSessionCoordinatorViewModel` enforces single-draft conflict guard, app-launch Draft Recovery dialog, and Bottom Navigation lock (hidden/locked during `ACTIVE` workout, unlocked while `PAUSED` including on the read-only Paused Workout view) | Centralizes PRD §4.1 & §5.7 session navigation guardrails across top-level tabs without leaking draft/DAO logic into Composables. |
| ENG-19 | 2026-11-24 | Replaced M2 Plan card `Edit Plan` primary button with `Start Workout` CTA (keeping Edit in overflow), added M3 Dashboard Start/Resume hero card and Plans paused-draft banner | Aligns with `docs/design/1 · Dashboard & Master Data.png` Screens 1–3 while keeping full Dashboard statistics, calendar preview, and recent workout cards scoped to Milestone 5. |

---

## Engineering Decisions (Milestone 4)

| ID | Date | Decision | Rationale |
|---|---|---|---|
| ENG-20 | 2026-11-24 | Resolve Exercise display names in History/Detail/Edit/Search via `liveExerciseNamesById[exerciseId] ?: exerciseNameSnapshot` | Honors PRD §5.1 confirmed Global Rename across history while preserving `exercise_name_snapshot` immutably in SQLite for deleted tombstones and offline backups. |
| ENG-21 | 2026-11-24 | Deterministic chronological PR sweep (`PersonalRecordCalculator.rebuildAll` & `computeHighlightsBySession`) powers both transactional `PersonalRecordProjection` recalculation and History/Detail PR badges | Guarantees oldest-valid-source tie handling on edit/delete (PRD §5.13), prevents stale `source_set_id` FKs during set replacement, and renders multi-session PR badges matching `docs/design/3 · History, Calendar & Analytics.png` without any Room schema migration (`SCHEMA_VERSION` remains `1`). |
| ENG-22 | 2026-11-24 | Deferred-commit 5-second Undo via `@Singleton PendingSessionDeletionCoordinator` | Soft-hides deleted sessions immediately across History & Calendar and commits atomic `DeleteWorkoutSessionUseCase` + PR rebuild on 5s expiry (or superseding delete), ensuring lossless Undo without re-insert ID churn and consistent Undo banners when deleting from Workout Detail. |
| ENG-23 | 2026-11-24 | Exposed Calendar entry points from both `HistoryScreen` TopAppBar and a lightweight `Activity Calendar` card on `DashboardScreen` | Keeps Calendar directly reachable during M4 per PRD §4 while deferring full Dashboard KPIs and the weekly Activity Calendar strip preview to Milestone 5. |
| ENG-24 | 2026-11-24 | Added explicit `Ends next day (+1d)` toggle alongside Date / Start / End pickers in `EditWorkoutScreen` and kept M4 UI copy in English consistent with M0–M3 | Supports editing midnight-crossing sessions cleanly alongside strict `End >= Start` and no-future-date validation (PRD §5.14) while keeping `activeDurationSeconds` unchanged; full Indonesian/English localization remains scoped to Milestone 7. |

---

## Engineering Decisions (Milestone 5)

| ID | Date | Decision | Rationale |
|---|---|---|---|
| ENG-25 | 2026-11-24 | Chart library technical spike (PRD §10.7; TA §13): selected custom Jetpack Compose `Canvas` components (`SessionLineChartCard`, `AnalyticsBarChartCard`) over Vico / MPAndroidChart | Sanctioned by PRD §10.7; keeps production dependencies minimal and offline-buildable, matches `docs/design/3 · History, Calendar & Analytics.png` Screen 5 callout/gridline styling in Light & Dark themes, omits missing dates without fake zeros, and supports native tap-to-select & tap-to-open-Detail (`pointerInput`) with accessibility semantics. |
| ENG-26 | 2026-11-24 | Balanced Dashboard defaults to `This Month` period with Monday-first `This Week` and weekly Activity Calendar strip preview | Aligns directly with PRD §5.11, §7, and `docs/design/1 · Dashboard & Master Data.png` Screen 1 (`Bulan ini` selected) while surfacing frequency, sets, reps, volume, and average duration in one compact view. |
| ENG-27 | 2026-11-24 | Analytics global date filter (`Global: 3m` default) with per-tab local date overrides (`Use global` reset) | Implements PRD §5.12 global-plus-local-override requirement cleanly inside `AnalyticsViewModel` without duplicating data queries; selecting a new Global range resets overrides consistently across tabs. |
| ENG-28 | 2026-11-24 | Reactive `AnalyticsEngine` & `DashboardAggregator` observe `WorkoutSessionRepository`, `ExerciseRepository`, and `PendingSessionDeletionCoordinator` | Guarantees Dashboard KPIs, Exercise Progress charts, Volume rankings, and PR Detail/Progression History recalculate immediately on History edits, deletions, 5-second Undo cancellations, and Global Exercise Renames without requiring extra Room schema tables (`SCHEMA_VERSION` stays `1`). |

---

## Engineering Decisions (Milestone 6)

| ID | Date | Decision | Rationale |
|---|---|---|---|
| ENG-29 | 2026-11-24 | XLSX Writer technical spike (PRD §10.6; TA §10): selected zero-dependency Custom Streaming OOXML Writer (`XlsxExportWriter`) in Kotlin using `java.util.zip.ZipOutputStream` over Apache POI / fastexcel | Keeps APK size overhead at 0 KB, avoids Android JDK/XML reflection issues, streams rows with O(1) heap footprint (JDK 17 `-Xmx128m` spike: 3,000 sessions / 45,000 sets / 48,870 rows wrote in 955 ms with 42.26 MB peak heap), and verified on Android API 36 emulator via SAF pull & XML/schema validation. |
| ENG-30 | 2026-11-24 | Added `kotlinx-serialization-json` (`1.7.3`) and `kotlin-serialization` plugin via Gradle Version Catalog (`gradle/libs.versions.toml`) for `.gymbackup` archive serialization | Eliminates fragile manual JSON parsing/escaping, ensures strict typed schema validation for all 9 permanent Room tables + `manifest.json`, and keeps offline builds reproducible with zero network permissions. |
| ENG-31 | 2026-11-24 | Added minimal `SettingsOverviewScreen` reachable via Settings icon (`Icons.Default.Tune`) in both `DashboardScreen` and `WorkoutScreen` TopAppBar | Matches `docs/design/4 · Settings, Data Management & Onboarding.png` Screen 2 and PRD §4 navigation hierarchy (`Dashboard`/`Workout` → `Settings` → `Data Management`) while keeping General, Workout, Rest Timer, and About preference editors scoped to Milestone 7. |
| ENG-32 | 2026-11-24 | Preserve `ActiveWorkoutDraft` and `UserPreferences` untouched during Restore, and sanitize dangling nullable FKs in `FinalizeWorkoutSessionUseCase` (`sanitizeForeignKeysForRestoredDatabase`) | Honors PRD §5.15 (Restore replaces only the 9 permanent tables). If a preserved draft references a `planId` or `exerciseId` absent from the restored database, finalizing the draft safely nulls only missing FK columns via `DataManagementDao` while keeping immutable snapshot names/types intact, preventing `SQLiteConstraintException` crashes. |
| ENG-33 | 2026-11-24 | Enforced 2-stage Reset All Data confirmation requiring exact uppercase `"RESET"` keyword, and isolated automatic backup status into a separate `gym_tracker_backup_status` DataStore (`BackupMetadataStore`) | Prevents accidental destructive wipes (PRD §5.18; Figma Screen 6) and guarantees Reset All Data clears all 12 Room tables, internal auto/safety/staging backups, operational backup status, Rest Timer alarms, and WorkManager retry jobs without modifying `UserPreferences` or touching external manual backup files. |
| ENG-34 | 2026-11-24 | Implemented `AutoBackupRetryWorker` using Hilt `@EntryPoint` (`AutoBackupWorkerEntryPoint`) with exponential backoff (30s base, max 3 attempts) | Enables reliable background WorkManager retries on automatic backup failure without adding `hilt-work` or overriding default `WorkManagerInitializer`, keeping Room `SCHEMA_VERSION` at `1` and preserving full offline isolation. |

---

## Engineering Decisions (Milestone 7)

| ID | Date | Decision | Rationale |
|---|---|---|---|
| ENG-35 | 2026-11-25 | Instant in-app bilingual localization (`Bahasa Indonesia` default + `English`) via `res/values/strings.xml`, `res/values-in/strings.xml`, and `ProvideAppLocale` (`LocalizedContextWrapper` overriding `resources`/`assets` while delegating `Activity` methods) | Delivers instant zero-restart Indonesian/English switching on API 26–36 without adding `androidx.appcompat` or switching `MainActivity` off `ComponentActivity`, preserves SAF & System Settings intents cleanly, localizes background `RestTimerNotificationHelper` alerts, keeps user-generated data untranslated (PRD §5.17), and keeps the Reset confirmation keyword exact `"RESET"` (Figma Screen 6; `ENG-33`). |
| ENG-36 | 2026-11-25 | Added `autoStartRestTimer: Boolean = true` to `UserPreferences` / `DataStorePreferencesRepository` alongside existing list view and category sort preferences in `WorkoutSettingsScreen` | Exposes the PRD §5.6 hybrid Rest Timer rule (auto-start on Complete Set or manual-only) cleanly in Workout Settings while preserving full backward compatibility with existing M3 tests and never storing target sets/reps/weights on Plans (PRD §5.17). |
| ENG-37 | 2026-11-25 | Bundled static `Inter` TrueType fonts (`inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf`, `inter_bold.ttf`, 272 KB total, SIL OFL 1.1) in `app/src/main/res/font/` and enabled `InterFontFamily` in `Type.kt` | Fulfills `docs/design/TOKENS.md` typography specification completely offline with zero network/GMS font provider dependency and minimal APK overhead. |
| ENG-38 | 2026-11-25 | Root `AppPreferencesViewModel` gates `OnboardingScreen` on `isLoaded && !onboardingCompleted && !sessionState.hasDraft` | Prevents cold-start theme/onboarding flicker before DataStore emits its first snapshot, ensures Onboarding never covers M3 Draft Recovery (`Resume workout?`), and ensures M6 `Reset All Data` preserves `onboardingCompleted = true` so Onboarding never re-appears after Reset. |
| ENG-39 | 2026-11-25 | Explicit R8 keep rules in `app/proguard-rules.pro` for domain enums, `kotlinx-serialization` backup DTOs, `AutoBackupRetryWorker`, and Alarm/Boot receivers | Prevents R8 release minification (`isMinifyEnabled = true`, `isShrinkResources = true`) from breaking `enumValueOf<T>()` in Room `TypeConverters`, DataStore Preferences, and `BackupValidator`, or reflective serialization/WorkManager/BroadcastReceiver instantiation. Verified with clean `assembleRelease` (`2.7 MB` APK) and `lintRelease` (`0` errors). |
| ENG-40 | 2026-11-25 | Multi-SDK Robolectric API 26/31/33/34 compatibility tests + 1,000-session / 10,000-set scale suite + API 36 on-device instrumented & E2E QA (`docs/RELEASE_BUILD_AND_QA.md`) | Local Android SDK has only the API 36 AVD image installed; combining multi-SDK Robolectric (`ReleaseQaApiCompatibilityTest`), large-dataset scale/ENOSPC tests (`ReleaseQaScaleAndResilienceTest`), and live API 36 `connectedDebugAndroidTest` + full-journey E2E verifies all PRD §9 Release Gate criteria while transparently documenting the local emulator API scope and OS Force Stop / OEM battery limitations. |
| ENG-41 | 2026-11-25 | Complete M2–M6 Indonesian & English localization via reactive `prefs.language` / `AppLocaleManager.javaLocale` + `AppLocaleManager.localizeDomainError`, keeping established M7 gym/nav terms (`Workout`, `Plan`, `Exercise`, `Category`, `Set`, `Reps`, `Volume`, `PR`, `Rest Timer`) | Ensures 100% localized UI labels, dialogs, dates/days, durations, PR labels, and validation/snackbar messages across M2–M6 with instant zero-restart ID↔EN switching while keeping pure domain validators locale-independent and preserving all existing JVM test contracts (approved by PO). |
| ENG-42 | 2026-11-25 | Final vector adaptive launcher icon (`ic_launcher_background`, `ic_launcher_foreground`, Android 13+ `ic_launcher_monochrome`), `values-night/themes.xml` cold-start Dark Mode window theme, and conditional release `signingConfigs` in `app/build.gradle.kts` (`keystore.properties` / `GYMTRACKER_*` env vars + `keystore.properties.example`) | Replaces placeholder launcher art with brand cobalt gradient + barbell/progression-chevron vector and Android 13+ Themed Icon support, eliminates Dark Mode cold-start white flash, and enables secure zero-secret release signing for `assembleRelease` & `bundleRelease` (`.aab`) with clean unsigned fallback when credentials are absent (approved by PO). |
| ENG-43 | 2026-11-25 | UI/UX polish & bugfixes: structured `DateTimeValidationErrorType` in `HistoryDateTimeValidator`/`EditWorkoutScreen`, enlarged gym-friendly touch targets (`40dp–44dp`), `CalendarScreen` vertical scroll + `navigationBarsPadding()`, localized `DashboardScreen` `Sen..Min` weekly strip & compact 360dp KPI/tab labels (`Umum`) | Fixes locale-fragile `.contains("Future")` date-error highlighting bug, prevents bottom-caption overlap with 3-button system nav bar on 6-week Calendar months, and eliminates Indonesian text ellipsis on 360dp (720×1280) screens. |
| ENG-44 | 2026-12-07 | UI/UX Polish Paket 1 (zero new dependencies): Cobalt hero gradient (`heroEnd` token + `drawWithCache`), KPI icon badges, `EmptyStateCard` tonal icon circle, `tabularNumerals()` (`tnum`) across timers/metrics, `TopAppBarDefaults.pinnedScrollBehavior()`, smooth `NavHost` transitions, animated/haptic set completion & drag-reorder, visual Rest Timer progress bar + sheet ring (`drawWithCache`), `AnalyticsCharts` `drawWithCache`/`drawBehind` optimization, full `edge-to-edge` IME insets + `isNavigationBarContrastEnforced = false`, `contentType` on all Lazy layouts, and `rememberSaveable` on interactive picker/dialog states | Aligns UI/UX and Compose rendering hygiene with `mobile-android-design`, `edge-to-edge`, `adaptive`, `jetpack-compose-performance`, and `ponytail` guidelines while preserving 100% of M0–M8 domain/DB/localization contracts and zero new dependencies. |
| ENG-45 | 2026-12-08 | UI/UX Polish Paket 2 (Workout ergonomics, Master Data scannability & Analytics clarity): `addSet(..., copyPreviousValues = true)` + `FocusSet` auto-focus/select-all; PO-confirmed Option 2 `showUncompletedSetsDialog` allowing explicit `includeUncompletedValidSets` choice on Summary save; 2-row labeled Bodyweight set layout in Active Workout & Edit Workout with 360dp-safe `Tambahan (+)` / `TAMBAHAN (+KG)` labels; `ExerciseNameModifiers` quick variation chips in `ExerciseEditorDialog` + `ExerciseTypeIconBadge`; Plan card `lastUsedAtByPlanId` & numbered exercise preview; Analytics Y-axis min/max labels, first-to-latest trend summary, auto-recommended exercise metric, readable durations, and `Semua Tab: 3 Bulan` / `/minggu` copy polish | Reduces gym-floor input friction during multi-set workouts while preventing accidental silent saving of auto-copied unchecked sets (Option 2 guard), improves 360dp Bodyweight legibility without ellipsis, speeds up exercise variation naming, and makes Analytics trends scannable at a glance with zero Room schema changes (`SCHEMA_VERSION` stays `1`). |
| ENG-46 | 2026-12-08 | Tab-switching performance & Rest Timer live ongoing notification + quick sound toggle (verified on physical vivo V2441 Android 16): injected `DispatcherProvider` (`Dispatchers.Default`) into all 6 top-level ViewModels with lazy per-tab caching in `AnalyticsViewModel`, switched bottom-nav `NavHost` transitions to `EnterTransition.None`/`ExitTransition.None` (preserving slide/fade for detail screens), and restricted `WorkoutScreen` to collect only the active sub-tab ViewModel; added silent chronometer-based ongoing Rest Timer notification (`rest_timer_ongoing`, `setUsesChronometer(true)` + `setChronometerCountDown(true)` + `Skip` action, zero foreground service), switched small icon to `R.drawable.ic_launcher_monochrome`, fixed foreground expiry to emit configured completion notification, and added a 2-way synced `Notification Sound` switch inside the Rest Timer bottom sheet | Real-device `gfxinfo` profiling on vivo V2441 (API 36) caught a 300ms UI-thread/dual-layer tab-switch spike and reduced it (`50th`: `19ms→15ms`, `50th GPU`: `12ms→8ms`, `99th`: `300ms→200ms` even in Debug); native SystemUI chronometer delivers a live status-bar/shade countdown with zero foreground-service overhead while keeping audio/silent controls 1 tap away mid-workout. |
