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
