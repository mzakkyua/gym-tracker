# AGENTS.md — Gym Tracker Project Memory & Workflow

Compact source-of-truth brief for any AI coding agent working on **Gym Tracker**. Read this file first; open deeper docs **only for the specific section you are changing** to conserve context tokens.

---

## 1. Project Snapshot (Current Baseline)

- **App:** Gym Tracker (`com.cycoel.gymtracker`; debug suffix `.debug`)
- **Platform & SDK:** Android Native, Kotlin, Jetpack Compose (Material 3 + bundled Inter font), `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36`, `versionName = 0.1.0` (`versionCode = 1`)
- **Stack:** Room SQLite (`SCHEMA_VERSION = 1`, 12 entities, exported `app/schemas/com.cycoel.gymtracker.data.local.database.GymTrackerDatabase/1.json`), DataStore Preferences, Hilt, WorkManager, Navigation Compose, `kotlinx-serialization-json`, custom Compose `Canvas` charts, custom streaming OOXML `.xlsx` writer
- **Status:** **MVP Milestones M0–M8 + Post-MVP & UI/UX Polish (Paket 1 & 2) Completed** (`108/108` JVM/Robolectric tests across 30 suites, `3/3` API 36 instrumented tests, `lintDebug` & `lintRelease` 0 errors, R8 release APK `2.70 MB`, full ID/EN localization, adaptive + monochrome launcher icon, conditional release signing config, Paket 1 edge-to-edge/IME/motion/haptics/tnum/Compose performance polish + Paket 2 workout auto-copy/focus, Option 2 unchecked-sets dialog, 2-row Bodyweight layout, quick exercise modifiers, Plan last-used preview, and Analytics Y-axis/trend/auto-metric polish verified via Light/Dark API 36 emulator audits)
- **Known Post-MVP Next Steps:** Physical multi-OEM device testing (Android 8–14), upload keystore generation & Play Store listing assets, or v0.2+ feature roadmap.

---

## 2. Role Boundary & Non-Negotiable Guardrails

- **Role:** Agent = *Implementation Engineer*; User = *Product Owner*. Never silently redefine product behavior, drop scope, or add unrequested features beyond the active milestone.
- **Conflict Priority:** Confirmed PRD (`docs/GYM_TRACKER_PRD.md`) > `docs/TECHNICAL_ARCHITECTURE.md` > existing code. **If code conflicts with PRD, report the conflict instead of assuming code is correct.**
- **Offline & Privacy:** 100% local-only single-user. **ZERO `INTERNET` permission**, no login, no backend/cloud sync, no ads/telemetry/analytics SDKs. Never log private workout notes.
- **Auto Backup Excluded:** Keep `android:allowBackup="false"`, `app/src/main/res/xml/backup_rules.xml`, and `app/src/main/res/xml/data_extraction_rules.xml`.
- **Domain Invariants:**
  - Personal Exercise list only (no built-in library); Plan-only workouts (active plans only); Plan snapshots & tombstones protect active and historical sessions.
  - Canonical weight stored as integer milligrams; Weighted `0 kg` valid; per-set Bodyweight mode (`Reps Only` / `Added` / `Assisted`); 4 PR types (`Max Weight`, `Max Reps`, `Max Volume`, `Max Duration`).
  - Timestamp-based Rest Timer (`AlarmManager` + `SCHEDULE_EXACT_ALARM` check + inexact fallback + `BOOT_COMPLETED`; never promise post-Force-Stop delivery).
  - `.gymbackup` v1 (ZIP + 10 JSON + SHA-256, max 7 verified auto backups, atomic write, unencrypted warning); atomic Replace All Restore with Safety Backup preserving `ActiveWorkoutDraft` & `UserPreferences`; 2-stage `"RESET"` clearing all 12 tables + internal auto backups while preserving `UserPreferences` & external files.
- **Database & Build Safety:**
  - Never add `fallbackToDestructiveMigration()`. Never bump Room `SCHEMA_VERSION` without an approved migration + migration test.
  - Keep `app/proguard-rules.pro` aligned with Room entities, domain enums, `kotlinx-serialization` DTOs, WorkManager workers, and BroadcastReceivers.
  - UI must not access DAOs directly; business logic lives in `domain/`; multi-table mutations must be transactional.

---

## 3. Codebase Map (`app/src/main/kotlin/com/cycoel/gymtracker/`)

- Root — `GymTrackerApplication.kt`, `MainActivity.kt`
- `app/` — `navigation/`, `ui/` (`GymTrackerApp`, `AppPreferencesViewModel`)
- `core/` — `common/`, `i18n/` (`ProvideAppLocale`, `tr()`), `time/`, `ui/` (theme/tokens/Inter typography), `units/`, `validation/`
- `data/` — `local/` (Room DB/entities/DAOs/migrations), `preferences/` (DataStore), `repository/`, `backup/`, `export/` (CSV ZIP + streaming XLSX), `di/`
- `domain/` — `model/`, `repository/`, `masterdata/`, `workout/`, `timer/`, `history/`, `pr/`, `analytics/`, `datamanagement/`
- `feature/` — `dashboard/`, `workout/`, `plans/`, `exercises/`, `categories/`, `session/`, `history/`, `calendar/`, `analytics/`, `datamanagement/`, `settings/`, `onboarding/`
- `platform/` — `alarm/`, `boot/`, `notification/`, `di/`
- `app/src/main/res/` — `values/strings.xml` (EN), `values-in/strings.xml` (ID default), `font/inter_*.ttf`, `xml/backup_rules.xml`, `xml/data_extraction_rules.xml`
- Tests — `app/src/test/kotlin/com/cycoel/gymtracker/` (JVM + Robolectric API 26/31/33/34 + scale QA) & `app/src/androidTest/kotlin/com/cycoel/gymtracker/` (on-device & Room migration)

---

## 4. On-Demand Reference Index (Read Only What You Need)

Do **not** load every doc at session start. Open only the relevant file/section:
- Product rules & acceptance criteria → `docs/GYM_TRACKER_PRD.md`
- Architecture & schema contracts → `docs/TECHNICAL_ARCHITECTURE.md`
- Handoff guardrails & DoD → `docs/CODING_AGENT_HANDOFF.md`
- UI visual specs → `docs/design/`
- Engineering decision log (`ENG-01`–`ENG-45`) → `DECISIONS.md` (read tail or grep ID)
- Milestone history → `IMPLEMENTATION_STATUS.md`
- Release Gate matrix, signing & known limitations → `docs/RELEASE_BUILD_AND_QA.md`

---

## 5. Mandatory 4-Phase Workflow

If skill `milestone-delivery` is available (`.agents/skills/milestone-delivery/SKILL.md` or `~/.gemini/config/skills/milestone-delivery/SKILL.md`), follow it; otherwise enforce these 4 phases directly:

1. **DISCOVERY ONLY (Before Coding):** Read only relevant docs & code → produce requirement map, gap analysis, evidence-based technical spike (if needed), file impact map, risk register, test plan, and decisions needing approval. **No code, dependency, config, or Git edits until User gives `GO`.**
2. **Incremental Implementation:** Implement strictly per approved decisions and milestone scope without regressing M0–M8 contracts.
3. **Evidence-Based Verification:** Never claim success without running and reporting actual outputs:
   - `./gradlew assembleDebug assembleRelease testDebugUnitTest lintDebug lintRelease --no-daemon`
   - `./gradlew connectedDebugAndroidTest --no-daemon` + emulator smoke test when platform/UI/migration behavior changes
   - Confirm merged manifests still have **no `INTERNET` permission** and `android:allowBackup="false"`
   - Audit Light & Dark Mode + ID/EN localization for UI changes
4. **Docs, Cleanup & Clean Commit:**
   - Shut down any temporary emulator/daemon processes.
   - Update `IMPLEMENTATION_STATUS.md`, `DECISIONS.md`, and **Section 1 of this `AGENTS.md`** if baseline status/schema/version changed.
   - Inspect `git status` and `git diff` (zero stray/scratch files or secrets), then create a clean conventional commit.
