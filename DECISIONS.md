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
