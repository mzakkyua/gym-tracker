# GYM TRACKER --- TECHNICAL ARCHITECTURE

**Versi:** 1.0\
**Tanggal:** 11 November 2026\
**Status:** Recommended baseline; stack belum disahkan secara formal
oleh Product Owner.

## 1. Technical Direction

Rekomendasi arsitektur: - Native Android. - Kotlin. - Jetpack Compose +
Material 3. - Room / SQLite sebagai source of truth. - MVVM +
Repository + layered architecture. - Coroutines + Flow / StateFlow. -
DataStore untuk preferensi. - WorkManager untuk pekerjaan persisten yang
tidak membutuhkan ketepatan detik, seperti retry backup. - AlarmManager
untuk deadline Rest Timer yang presisi. - Hilt untuk dependency
injection (boleh ditinjau ulang bila menambah kompleksitas
berlebihan). - Single Activity; navigation Compose. - Satu app module
pada tahap awal; pecah module hanya bila ada alasan nyata.

### Android SDK

-   `minSdk = 26` (confirmed).
-   `targetSdk = 36` direkomendasikan untuk distribusi Google Play per
    persyaratan yang berlaku mulai 31 Agustus 2026; verifikasi ulang
    pada tanggal submission.
-   `compileSdk` mengikuti stable SDK yang kompatibel dengan Android
    Gradle Plugin pada saat implementasi.

## 2. Layering

``` text
Presentation (Compose Screens, ViewModels, UI State)
                 |
                 v
Domain (business rules, calculations, use cases)
                 |
                 v
Data (Repositories, Room DAOs, DataStore, Backup/Export)
                 |
                 v
Android Platform (AlarmManager, Notifications, SAF, WorkManager)
```

Rules: - UI tidak mengakses DAO langsung. - ViewModel tidak menyimpan
Activity/Context. - Repository menjadi pintu akses data. - Business
rules tidak diletakkan di Composable. - Source of truth adalah Room
untuk data workout. - DataStore hanya untuk preferences. - UI
menggunakan immutable state dan event/unidirectional data flow.

## 3. Suggested Package Structure

``` text
com.example.gymtracker/
  app/
    GymTrackerApplication
    MainActivity
    navigation/
  core/
    common/
    time/
    units/
    validation/
    ui/
    permissions/
  data/
    local/
      database/
      dao/
      entity/
      migration/
    repository/
    backup/
    export/
    preferences/
  domain/
    model/
    repository/
    usecase/
    analytics/
    pr/
    workout/
    timer/
  feature/
    dashboard/
    workout/
    plans/
    exercises/
    categories/
    history/
    calendar/
    analytics/
    settings/
  platform/
    alarm/
    notification/
    boot/
    storage/
```

Jangan membuat package/class berlebihan hanya demi pola. Struktur boleh
disesuaikan, tetapi batas tanggung jawab harus tetap jelas.

## 4. Data Model --- Recommended Logical Schema

### 4.1 Exercise

-   `id: UUID/String`
-   `name`
-   `normalizedName`
-   `type: WEIGHTED | BODYWEIGHT | DURATION`
-   `lifecycle: ACTIVE | ARCHIVED | DELETED`
-   `createdAt`, `updatedAt`, `deletedAt?`

`normalizedName` dibuat dari trim + collapse whitespace +
case-insensitive normalization. Pertimbangkan Unicode NFC. Exercise
deleted menjadi tombstone jika masih direferensikan. Saat nama boleh
digunakan ulang, lepaskan unique active-name key dari tombstone lama
tanpa mengubah snapshot histori.

### 4.2 Category

-   `id`
-   `name`
-   `normalizedName` (unique)
-   `sortOrder`
-   `createdAt`, `updatedAt`

### 4.3 ExerciseCategory

-   `exerciseId`
-   `categoryId`
-   Composite primary key.
-   FK cascade ketika Category dihapus.
-   Jangan menghapus Exercise atau workout history ketika Category
    dihapus.

### 4.4 WorkoutPlan

-   `id`
-   `name`
-   `lifecycle: ACTIVE | ARCHIVED | DELETED`
-   `createdAt`, `updatedAt`, `deletedAt?`
-   Plan name tidak unique.

### 4.5 WorkoutPlanExercise

-   `id`
-   `planId`
-   `exerciseId`
-   `position`
-   `createdAt`
-   Unique `(planId, exerciseId)` dan unique `(planId, position)`.
-   Referensi ke Exercise tombstone tetap valid agar Plan lama masih
    bisa digunakan.
-   Jika Exercise dihapus dari Plan, relasi dihapus; jika Exercise
    master dihapus permanen, referensi lama tetap dipertahankan sebagai
    tombstone sampai Plan item dihapus.

### 4.6 WorkoutSession

-   `id`
-   `planId?` (nullable jika Plan master dihapus)
-   `planNameSnapshot`
-   `startedAt`
-   `endedAt`
-   `activeDurationSeconds`
-   `timezoneId/offsetAtSession`
-   `note`
-   `savedAt`
-   `schemaVersion`
-   Session tersimpan adalah satu-satunya sumber History/Analytics/PR.

### 4.7 WorkoutSessionExercise

-   `id`
-   `sessionId`
-   `exerciseId?` (referensi historis/tombstone)
-   `exerciseNameSnapshot`
-   `exerciseTypeSnapshot`
-   `position`
-   `status` derived/cache: COMPLETED \| SKIPPED
-   Snapshot harus cukup untuk menampilkan history meski master Exercise
    berubah atau hilang.

### 4.8 WorkoutSet

-   `id`
-   `sessionExerciseId`
-   `position`
-   `status: COMPLETED`
-   `bodyweightMode?: REPS_ONLY | ADDED_WEIGHT | ASSISTED_WEIGHT`
-   `weightMg?` (canonical integer milligrams)
-   `reps?` (integer)
-   `durationSeconds?`
-   `createdAt`, `updatedAt`
-   Validasi domain memastikan kombinasi field sesuai snapshot Exercise
    type/mode.

### 4.9 ActiveWorkoutDraft

-   Satu record aktif.
-   Snapshot Plan dan Session Exercise.
-   Set draft, note, timestamps, active duration accumulator.
-   `workoutState: ACTIVE | PAUSED`.
-   Rest timer state: `timerStatus`, `timerDurationSeconds`,
    `timerStartedAt`, `timerDueAt`, `remainingSecondsAtPause`.
-   Draft tidak ikut backup/export permanen.
-   Draft harus autosave dengan transaksi setelah aksi penting dan
    periodic-safe checkpoints.

### 4.10 PersonalRecordProjection

-   `id`
-   `exerciseId`
-   `recordType: MAX_WEIGHT | MAX_REPS | MAX_VOLUME | MAX_DURATION`
-   `valueCanonical`
-   `sourceSessionId`
-   `sourceSessionExerciseId`
-   `sourceSetId?`
-   `achievedAt`
-   Projection/cache, bukan sumber kebenaran. Rebuild dari
    WorkoutSet/Session ketika ada edit/delete.
-   Tie: nilai sama bukan new PR; source record tertua menjadi current
    representative.

### 4.11 Preferences

DataStore: - language - theme - preferredWeightUnit -
defaultRestDuration - audio/visual/vibration settings - view
preferences - onboarding completed/skipped - preferences tidak masuk
backup dan dipertahankan oleh Reset All Data.

## 5. Key Data Integrity Rules

-   Master Exercise ID tidak berubah saat rename.
-   Exercise type snapshot disimpan pada WorkoutSessionExercise.
-   Session Exercise name/type snapshot melindungi histori.
-   Plan name snapshot disimpan di WorkoutSession.
-   Plan edit tidak menulis ulang session snapshot.
-   Plan deletion tidak menghapus session.
-   Exercise deletion menggunakan tombstone bila masih ada referensi.
-   Category deletion hanya menghapus category relation.
-   Set/Session/PR changes dilakukan dalam transaksi.
-   Jangan menggunakan `fallbackToDestructiveMigration`.
-   Room schema JSON disimpan di version control.
-   Setiap perubahan schema harus punya migration path dan test.

## 6. Calculations

### Weight storage and unit conversion

Simpan weight sebagai integer milligrams untuk menghindari
floating-point conversion drift. UI menerima maksimal dua decimal places
dalam kg/lb. Convert ke canonical unit sekali saat input; display
convert dari canonical.

### Volume

-   Weighted: `weightKg × reps`.
-   Bodyweight Added Weight: `addedWeightKg × reps`.
-   Other modes/types: no volume.
-   Session Exercise volume = sum eligible set volume.
-   Workout total volume = sum Session Exercise volumes.
-   Duration additional weight does not create volume.

### PR

-   Max Weight: max positive load per set; Weighted, Added Weight,
    Duration Additional Weight.
-   Max Reps: max reps per valid set across rep-based modes.
-   Max Volume: max Exercise total volume per session.
-   Max Duration: max duration seconds per Duration set.
-   Strictly greater value creates a new PR; equal value is not a new
    PR.
-   Rebuild projection after history edit/delete.
-   Historical edit recalculation should not produce celebratory "new
    PR" notifications; recommendation is silent recalculation.
-   Save of a new workout may show PR notification if a new record is
    created.

### Exercise status

Derived from count of valid completed sets: - `> 0` =\> COMPLETED - `0`
=\> SKIPPED

### Session save validation

-   Validate every set.
-   Valid incomplete rows are auto-completed at save.
-   Invalid/incomplete rows are excluded after warning/confirmation.
-   Require at least one valid set in the session.

## 7. Rest Timer Architecture

### State model

Use persisted absolute deadline, not a decrement-only UI counter: -
`RUNNING`: `timerDueAt` persisted. - `PAUSED`: `remainingSecondsAtPause`
persisted. - `IDLE/FINISHED`: no active deadline.

UI countdown derives remaining time from `timerDueAt - currentTime`; UI
ticker is presentation only.

### Scheduling

-   Use AlarmManager exact alarm only after checking
    `canScheduleExactAlarms()`.
-   Permission: `SCHEDULE_EXACT_ALARM`, requested contextually.
-   If denied: fallback to in-app timer/inexact notification behavior
    and communicate limitation.
-   Android 13+: separately request POST_NOTIFICATIONS at a relevant
    moment.
-   Notification sound/vibration/visual behavior must respect app
    preferences and Android notification-channel/system settings.
-   On Android 8+, create notification channel(s).
-   Do not run a perpetual foreground service just to decrement seconds.
-   On app process death/swipe-away, AlarmManager event can still
    trigger a receiver and post notification, subject to platform/OEM
    restrictions.
-   Force Stop is out of scope for guaranteed continuation.
-   On reboot, alarms are cleared; persist deadline in draft and
    re-schedule via BOOT_COMPLETED receiver after app has been launched
    and required permissions are available. If deadline has passed, post
    notification on restore when possible.
-   When workout pauses, cancel alarm and persist remaining time.
-   When resumed, compute new deadline and schedule.
-   When timer ends, notification fires once; manual restart only.
-   Only one global timer. Starting while running prompts Restart or
    Continue.
-   Complete Set auto-starts the timer. Editing a completed set does not
    reset it.

### Time source considerations

-   Use wall-clock deadline for persistence/reboot recovery.
-   For within-boot elapsed timing, consider elapsedRealtime plus
    wall-clock metadata to handle clock changes. Define a single
    TimerClock abstraction and test time changes.
-   Timer accuracy is best effort under Android battery/OEM
    restrictions; do not promise after Force Stop.

## 8. Background Work

WorkManager: - Retry failed automatic backup. - Run non-urgent
maintenance/cleanup. - Do not use WorkManager as a second-by-second
timer. - Backup after Save can be attempted immediately using a
repository/use case; on failure enqueue unique retry work. - Daily
backup check occurs at app first launch of local day; skip if a
successful backup already exists that day. - Retention cleanup runs only
after new backup has been fully written and validated.

## 9. Backup & Restore Design

### Automatic backup

-   Private app storage.
-   7 rolling files.
-   Trigger after each successfully saved workout.
-   Daily trigger on first app open if no successful backup today.
-   Exclude draft and preferences.
-   Unencrypted; UI warning.
-   Backup failure never rolls back a workout.
-   Never delete prior backup until replacement is fully committed.

### Manual backup

-   Android Storage Access Framework (Create Document).
-   User chooses destination.
-   `.gymbackup` custom ZIP format.
-   Excludes draft and settings.
-   Includes manifest + datasets + schema version + checksum.

### Suggested archive layout

``` text
manifest.json
data/
  workout_sessions.json
  session_exercises.json
  workout_sets.json
  workout_plans.json
  plan_exercises.json
  exercises.json
  categories.json
  exercise_categories.json
  personal_records.json
checksums/
  sha256.txt
```

### Restore transaction

1.  Read file to temporary location.
2.  Validate extension is not trusted alone; inspect archive entries.
3.  Protect against ZIP path traversal and oversized decompression.
4.  Validate manifest, schema version, checksum, required files, record
    counts, IDs, references, and enum values.
5.  Display restore summary.
6.  User confirms Replace All.
7.  Create temporary Safety Backup of current data.
8.  Import into staging DB or transaction.
9.  Validate FK and aggregate integrity.
10. Swap/commit atomically.
11. Success: delete temporary Safety Backup.
12. Failure: rollback, keep Safety Backup, show actionable error.

-   Reject incompatible newer backup schema.
-   No merge.
-   No restore of Android permissions.

## 10. Export

-   CSV files grouped by entity and packaged in ZIP.
-   XLSX one workbook, sheets: Workout History, Workout Plans,
    Exercises, Categories, Set Details, Personal Records.
-   Selective Export: one primary filter only (date range OR plan OR
    exercise).
-   Keep relationship IDs and minimum contextual snapshots.
-   Full export includes archived and retained tombstone references
    needed by history.
-   Use Android SAF to save.
-   CSV dates ISO 8601; values numeric; weight display unit selected at
    export time.
-   Validate XLSX library memory footprint with realistic datasets
    before choosing.
-   No CSV/XLSX import in MVP.

## 11. Backup System Auto Backup Exclusion

Product decision: disable Android Auto Backup and D2D restore. Do not
rely only on `android:allowBackup="false"` for Android 12+ because
behavior may vary by OEM.

Implementation tasks: - Set `android:allowBackup="false"` explicitly. -
Add legacy `fullBackupContent` rules for Android 11 and lower. - Add
`dataExtractionRules` for Android 12+ with cloud-backup and
device-transfer excluded/disabled as supported by target API. - Test
cloud restore and device-to-device transfer behavior on representative
devices/OEMs. - Keep manual `.gymbackup` export separate.

## 12. Database Migrations

-   Enable Room schema export and commit schema JSON.
-   No destructive migration.
-   Add automated migration only when schema diff is unambiguous.
-   Add manual Migration for rename/split/transform operations.
-   Write migration tests from each supported prior schema.
-   Restore format version is independent from Room schema version;
    define explicit import mapping.

## 13. Suggested Dependencies

Select stable versions compatible with compileSdk/AGP at implementation
kickoff: - Kotlin - Android Gradle Plugin - Compose BOM + Material 3 -
Lifecycle ViewModel + runtime compose - Navigation Compose - Room +
KSP - Kotlin Coroutines - DataStore - WorkManager - Hilt (or manual DI
if simpler) - AndroidX Core/Activity - Chart solution selected after
spike - XLSX library selected after memory/performance spike

Avoid pinning stale versions in this architecture document; lock exact
dependency versions in Gradle Version Catalog at project bootstrap and
update only with tested changes.

## 14. Testing Strategy

### Unit tests

-   Normalized name validation.
-   Exercise type/mode input validation.
-   Weight unit conversion.
-   Volume calculation.
-   PR calculation/ties/recalculation.
-   Previous Performance selection.
-   Session/Exercise status derivation.
-   Active duration pause/resume.
-   Timer deadline and pause/resume state.
-   Date/time validation.
-   Export selection/filter logic.

### Room integration tests

-   Foreign keys and delete/tombstone behavior.
-   Unique constraints.
-   Plan snapshots.
-   Session snapshots.
-   History edits and recalculation.
-   Migration from every prior schema.
-   Restore staging and transaction rollback.

### Instrumented/device tests

-   API 26 minimum.
-   API 31 exact alarm permission.
-   API 33 notification permission.
-   API 34+ foreground service restrictions (ensure no unnecessary FGS).
-   API 36 target behavior.
-   Swipe away Recent Apps.
-   Reboot and timer recovery.
-   Force Stop documented limitation.
-   OEM battery optimization behavior.
-   Notification channel sound/vibration.
-   Storage Access Framework manual backup/restore.
-   Low storage backup failure.
-   Reset All Data.
-   Light/Dark and Indonesian/English.

## 15. Technical Research References

-   Android architecture recommendations:
    https://developer.android.com/topic/architecture/recommendations
-   Android architecture guide:
    https://developer.android.com/topic/architecture
-   Room: https://developer.android.com/training/data-storage/room
-   Room migrations:
    https://developer.android.com/training/data-storage/room/migrating-db-versions
-   Exact alarms:
    https://developer.android.com/develop/background-work/services/alarms
-   AlarmManager API:
    https://developer.android.com/reference/android/app/AlarmManager
-   WorkManager:
    https://developer.android.com/reference/androidx/work/WorkManager
-   Auto Backup: https://developer.android.com/identity/data/autobackup
-   Google Play target API:
    https://developer.android.com/google/play/requirements/target-sdk
-   Foreground service types:
    https://developer.android.com/develop/background-work/services/fgs/service-types
