# CODING AGENT HANDOFF --- GYM TRACKER

**Purpose:** Portable implementation brief for Codex, Claude Code,
Antigravity, or another coding agent.\
**Product Owner:** User.\
**Status:** Implement only after reading the PRD and Technical
Architecture.

## 1. Your Role

You are the implementation engineer, not the Product Owner. Build the
Android application from the approved product specifications. Do not
silently redefine product behavior, remove scope, invent features, or
change data rules.

The Product Owner owns product decisions. If a requirement is ambiguous
and materially affects data integrity, UX, privacy, or scope, stop and
ask one focused question. For ordinary implementation details, choose
the simplest maintainable solution and document the choice.

## 2. Source of Truth

Read these documents first: 1. `GYM_TRACKER_PRD.md` 2.
`TECHNICAL_ARCHITECTURE.md`

Priority: - Explicitly confirmed product decisions in PRD take
precedence. - Technical Architecture contains recommended implementation
direction, not an immutable framework mandate. - If code conflicts with
the PRD, do not assume code is correct; report the conflict. - Maintain
`DECISIONS.md` and `IMPLEMENTATION_STATUS.md`.

## 3. Product Guardrails

-   Android native; Kotlin recommended.
-   Local-first, single-user, no login.
-   No backend, cloud sync, or network dependency in MVP.
-   No built-in Exercise Library.
-   No Free Workout; sessions start from an active Workout Plan only.
-   Workout Plan snapshot protects active and historical sessions.
-   Exercise/Category normalized uniqueness rules must be respected.
-   Data history must survive master data rename/archive/delete.
-   Draft is local only and excluded from backup/export.
-   Settings are excluded from backup and retained by Reset All Data.
-   Android Auto Backup and device transfer must be explicitly disabled.
-   Backup is unencrypted and must show warning.
-   Restore is Replace All, validated, atomic, and protected by Safety
    Backup.
-   Do not use destructive Room migration.
-   Do not promise Rest Timer after Force Stop.
-   Do not add analytics SDK, login, internet permission, ads, or
    telemetry without approval.

## 4. Implementation Order

### Milestone 0 --- Repository and project bootstrap

-   Inspect the existing repository before modifying it.
-   Report current structure, build status, SDK, dependencies, and
    tests.
-   Create a concise implementation plan.
-   Do not overwrite existing work without understanding it.
-   Establish Gradle Version Catalog and stable compatible dependency
    versions.
-   Configure minSdk 26; targetSdk 36 if Play distribution is intended,
    re-check current policy.
-   Create baseline Material 3 theme and navigation.

### Milestone 1 --- Persistence foundation

-   Room database and schema export.
-   DataStore preferences.
-   Repository boundaries.
-   Migration framework and migration tests.
-   Entities/DAOs for Exercise, Category, ExerciseCategory, WorkoutPlan,
    WorkoutPlanExercise, WorkoutSession, WorkoutSessionExercise,
    WorkoutSet, Draft, and PR projection.
-   Tombstone and snapshot behavior.

### Milestone 2 --- Master data

-   Exercise CRUD/archive/restore/permanent delete.
-   Normalized name validation.
-   Category CRUD, multi-category, list sorting.
-   Workout Plan CRUD/archive/restore/delete.
-   Plan Builder and drag/drop.
-   Deleted Exercise reference behavior.
-   Test historical reference safety.

### Milestone 3 --- Workout engine

-   Start Plan and snapshot.
-   Previous Performance.
-   Dynamic sets and all exercise modes.
-   Complete Set.
-   Validity checks.
-   Active Duration pause/resume.
-   Draft autosave/resume/discard.
-   Rest Timer with AlarmManager, permissions, notifications, boot
    recovery.
-   Summary and explicit Save.
-   Session transaction and PR calculation.

### Milestone 4 --- History and Calendar

-   History list/card views.
-   Search, combined filters, sorting.
-   Session detail.
-   Limited editing: date/time/note/set values, add/delete sets; no
    Exercise structure edits.
-   Delete confirmation and 5-second Undo.
-   Monthly calendar, day bottom sheet, contextual navigation.

### Milestone 5 --- Dashboard and Analytics

-   Dashboard summary and calendar preview.
-   Overall statistics.
-   Exercise Progress metrics and date filters.
-   Volume calculations.
-   Previous Session / Best Performance.
-   PR list, detail, history, notifications.
-   Recalculation after history edits/deletes.

### Milestone 6 --- Data Management

-   Automatic backup after workout save.
-   Daily backup on first app open if none successful that day.
-   Seven-backup retention.
-   Retry failed backup without rolling back workout.
-   Manual backup through SAF.
-   `.gymbackup` archive manifest and checksums.
-   Atomic Replace All restore with Safety Backup.
-   CSV ZIP and XLSX export.
-   Reset All Data.

### Milestone 7 --- Settings, onboarding, polish

-   Optional setup wizard.
-   Indonesian/English.
-   System/Light/Dark.
-   kg/lb.
-   Rest Timer preferences.
-   Settings categories.
-   Accessibility, empty states, errors, loading states.

### Milestone 8 --- Release QA

-   Run unit, integration, migration, instrumented, and regression
    tests.
-   Test on API 26 and modern Android versions.
-   Test swipe-away, reboot, permission denial, force-stop limitation.
-   Test backup/restore under low storage and corrupted archives.
-   Provide release build instructions and known limitations.

## 5. Required Engineering Practices

-   Compose UI must not access DAO directly.
-   ViewModels expose immutable UI state (StateFlow recommended).
-   Business rules live outside Composables.
-   Repository is the data access boundary.
-   Use transactions for multi-table writes and recalculations.
-   Use stable IDs; never use display names as foreign keys.
-   Use snapshot fields for historical presentation.
-   Use integer canonical weight storage (milligrams recommended).
-   Use timestamp-based timer; UI countdown is derived display only.
-   Do not use WorkManager as a precise countdown timer.
-   Do not create a permanent foreground service solely to decrement
    seconds.
-   No `fallbackToDestructiveMigration`.
-   Every migration must have a test.
-   Add indexes for common search/filter/foreign-key paths.
-   Avoid N+1 queries.
-   Add logs for diagnostics without logging private workout note
    contents.
-   No dependency/version upgrade without running tests.

## 6. Definition of Done for Every Feature

A feature is complete only when: 1. UI behavior matches PRD. 2.
Validation and error states are implemented. 3. Data persists correctly
across process death/relaunch where applicable. 4. Database
relationships and historical snapshots remain intact. 5.
Unit/integration tests cover business rules. 6. No regression in
existing features. 7. Accessibility and loading/empty/error states are
handled. 8. `IMPLEMENTATION_STATUS.md` and relevant docs are updated. 9.
Any deviation from PRD is explicitly reported, not silently shipped.

## 7. Critical Acceptance Tests

-   Exercise rename keeps same ID and history unified.
-   Exercise type change affects future sessions only.
-   Archived Exercise name remains reserved.
-   Deleted Exercise still works through retained Plan references.
-   Deleted Exercise name reuse does not corrupt old references.
-   Category deletion does not delete Exercise or workout history.
-   Plan names may duplicate; Exercise cannot duplicate in one Plan.
-   Plan rename/edit/delete does not mutate old session snapshots.
-   Archived Plan cannot start a new workout.
-   Plan must have at least one Exercise.
-   Bodyweight mode can vary by set.
-   Weighted 0 kg is valid; negative weight invalid.
-   Added/Assisted Weight must be positive.
-   Valid uncompleted set auto-completes at save.
-   Incomplete set is ignored only after warning/confirmation.
-   Session with no valid set cannot be saved.
-   Pause excludes time from Active Duration and pauses timer.
-   Swipe-away from Recent Apps does not intentionally cancel timer;
    Force Stop limitation is documented.
-   Previous Performance uses most recent relevant saved session.
-   Reps chart combines bodyweight modes; Weight/Volume do not treat
    assistance as load.
-   PR types and volume match PRD.
-   History edit/delete recalculates analytics and PR.
-   Restore invalid archive leaves current data untouched.
-   Restore failure rolls back and retains Safety Backup.
-   Automatic backup failure never undoes saved workout.
-   Retention never deletes old backup before new backup success.
-   Reset clears automatic backups and draft but retains settings.
-   Android system backup/device transfer is excluded and tested.

## 8. Agent Reporting Format

At the end of each milestone, report: - What was implemented. -
Files/modules changed. - Build/test commands and results. - Known
defects and limitations. - Decisions made as implementation
assumptions. - Deviations requiring Product Owner approval. - Next
milestone.

Do not claim tests passed unless they were actually run. Do not
fabricate screenshots, APK paths, or build outputs.
