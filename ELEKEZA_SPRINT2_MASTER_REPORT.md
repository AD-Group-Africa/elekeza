# Elekeza — Sprint 2 Master Report

**Date:** 2026-12-14
**Founder:** Harrison Muturi, Founder & CEO, AD Group
**Branch:** `consolidation/2026-11-19` · **HEAD:** `6247791e8feda831bea3ca77f6cbdfc50d2bb37d`
**Constraints honoured:** no commit, no push, no deployment, no architectural rewrite, no unrelated
feature work, no destructive Git operation. All test data was synthetic.
**Outcome:** **Sprint 2 complete.** Repo recoverable, import integrity fixed and tested, PostgreSQL 15.17
gate passed, documentation corrected, browser demonstration executed with evidence. **Awaiting founder
approval** before any commit, push or deploy.

---

## 1. Deliverables

| # | Report | Result |
|---|---|---|
| 1 | `ELEKEZA_SPRINT2_PRESERVATION_REPORT.md` | Backup verified; 266 deletions categorised; recovery strategy documented |
| 2 | `ELEKEZA_IMPORT_INTEGRITY_REPORT.md` | Grade/SNE/guardian fields now persisted or rejected; 13 regression tests |
| 3 | `ELEKEZA_POSTGRESQL_VERIFICATION.md` | 22/22 migrations, prod boot, validate, smoke — **PostgreSQL 15.17** |
| 4 | `ELEKEZA_DOCUMENTATION_RECONCILIATION.md` | 8 maintained files corrected; readiness claim withdrawn |
| 5 | `ELEKEZA_BROWSER_DEMO_REPORT.md` | 23/23 screens, 3 real actions, screenshots |
| 6 | This report | Consolidated changes, evidence, risks and next sprint |

## 2. Exact changes

### 2.1 Backend

| File | Change |
|---|---|
| `backend/src/main/kotlin/com/elekeza/backend/institution/InstitutionService.kt` | Import rewritten around validation-first rows: header subset check, 2 MB and 1000-row caps, grade normalisation, strict SNE parsing, guardian email/phone validation, phone/grade persistence, duplicate detection, field-level row errors; roster returns saved grade |
| `backend/src/main/kotlin/com/elekeza/backend/learner/LearnerProfile.kt` | Added nullable `gradeLevel` mapped to `grade_level` |
| `backend/src/main/resources/db/migration/V22__learner_grade_level.sql` | Additive nullable column; no applied migration edited |
| `backend/src/main/kotlin/com/elekeza/backend/teacher/TeacherController.kt` | `StudentDto.gradeLevel` so school staff can see the saved grade |
| `backend/src/test/kotlin/com/elekeza/backend/institution/InstitutionCsvImportTest.kt` | New 13-test regression class covering every affected field, limits, header, duplicates and roster |

### 2.2 Frontend

| File | Change |
|---|---|
| `frontend/src/features/admin/api.ts` | `SchoolLearner.gradeLevel` (the old `grade` field was never returned) |
| `frontend/src/features/admin/screens/SchoolAdminDashboardScreen.tsx` | Group by `gradeLevel` instead of `grade` |

No other frontend behaviour was changed.

### 2.3 Documentation

`README.md`, `docs/ROADMAP-AND-RELEASE.md`, `docs/DEVELOPMENT-AND-OPERATIONS.md`, `docs/PRODUCT.md`,
`docs/DATA-AND-API.md`, `docs/ARCHITECTURE.md`, `docs/ACCESSIBILITY-AND-LEARNING.md`,
`docs/SECURITY-AND-PRIVACY.md`. Detailed claim-by-claim table in
`ELEKEZA_DOCUMENTATION_RECONCILIATION.md`.

### 2.4 Evidence and tooling (new, not shipped code)

- `scripts/sprint2_analyse_changes.py` — read-only deletion categoriser
- `scripts/sprint2_browser_verify.mjs` — Playwright browser run (23 checks + screenshots)
- `scripts/sprint2_probe.mjs` — exact HTTP probe for the two mutations
- `sprint2-evidence/browser/` — `results.json`, `summary.md`, 24 screenshots
- `backups/sprint2-2026-12-14T1520/` — bundle, worktree archive, checksums, manifests

## 3. Test results (actually run)

| Check | Command | Result |
|---|---|---|
| Backend full suite | `cd backend && ./gradlew cleanTest test` | **BUILD SUCCESSFUL — 446 tests, 67 classes, 0 failures, 0 errors, 0 skipped** (8m 34s) |
| Import regression class | `./gradlew cleanTest test --tests "*InstitutionCsvImportTest*"` | **13/13 pass** |
| Existing tenancy suite | `./gradlew test --tests "*MultiTenantAuthorizationTest*"` | **11/11 pass** |
| Frontend typecheck | `cd frontend && npm run type-check` | **exit 0** |
| Frontend production build | `NEXT_PUBLIC_API_URL=http://localhost:8096 npm run build` | **exit 0**, 61 static/dynamic route entries |
| Frontend unit tests | `cd frontend && npm test` | **101/101 pass** (14 files) |
| PostgreSQL gate | `bash scripts/staging-gate.sh` | **GATE PASSED** — 22/22 migrations, validate, prod boot, auth smoke, teardown |
| Browser demonstration | `node scripts/sprint2_browser_verify.mjs` | **23/23 page checks pass**, 3/3 mutations, 0 HTTP 5xx |

Not run in Sprint 2: AI test suite (no code change; prior offline result 603 passed / 58 deselected),
E2E Playwright specification suite, load/performance tests, deployment pipeline, real-provider AI,
M-Pesa sandbox, SMS/email delivery.

## 4. Findings

### 4.1 Fixed

1. **Import silently discarded grade and guardian phone, and turned invalid SNE into NONE.** Now
   persisted or rejected with a field-level reason; 13 tests; verified through the UI.
2. **Imported grade was invisible to school staff.** `/api/teacher/students` returned no grade, so the
   dashboard showed every learner as "Unassigned". Now returns `gradeLevel`; browser shows
   "Grade 4 (1)" and "Grade 5 (1)" after import.
3. **Documentation overstated readiness.** Withdrawn dataset and pilot status, corrected credentials,
   messaging/class status, test and migration counts, CSRF method, AI health path, ports and PG version.

### 4.2 Found but not changed

1. **UI list refresh after mutations** — class creation and message sending succeed (201/200) but the
   list can lag a second. Cosmetic/latency; a UX pass is recommended, not a data defect.
2. **Two learner-list DTOs** — the admin dashboard uses `/teacher/students`, the learner register uses
   another endpoint with a different `grade` field. Consolidation is a refactor, out of Sprint 2 scope.
3. **Historical evidence contradicts corrected docs** — `release-evidence/` and `docs/engineering/`
   still describe class creation/messaging as open and PostgreSQL 16 as verified. They were left as
   historical artefacts and flagged in the documentation report.

## 5. Remaining risks

| Risk | Severity | Note |
|---|---|---|
| PostgreSQL 16 / deployment version never exercised in this sprint | High | Gate passed on PG 15.17 only; Docker daemon down, no PG16 binary. Must gate on the real target before release |
| Working tree uncommitted | High | Only the local backup protects it. Founder approval to commit is the single most valuable next step |
| Backup on same disk | High | Copy `backups/sprint2-2026-12-14T1520/` off-machine |
| Real AI provider unverified | High | No live key; quality, latency, safety and cost are unproven. AI r3 authorization still pending |
| Payments/SMS/email/storage mocked | High | No live money or delivery path was tested |
| Deployment/TLS/host unverified | High | Config exists; no deploy was performed by instruction |
| No backfill of early imports | Medium | Old rows have no grade/phone; source CSVs are not stored |
| Disk at ~99% during the sprint | Medium | Regenerable caches were removed; gate logs were lost in cleanup. Host needs capacity before more builds |
| Browser evidence is Chromium-only, desktop + 390 px | Medium | No Safari/Firefox, no screen reader, no real device |
| `PORT` env is ignored by the backend | Low | Binds 8080; documented. Render routing happens to work |
| Per-learner deletion workflow absent | Medium | Known pre-existing privacy gap, out of scope |

## 6. Proposed next sprint (Sprint 3)

**Theme: make the verified state durable, then close the pilot blockers that code can close.**

1. **Commit and tag the verified baseline** (founder approval; no push unless instructed). Copy the
   backup to external storage and test one restore.
2. **PostgreSQL target-version gate** — run the same gate on the exact managed/deployment version;
   add it to CI so it cannot drift. Record the result as the current evidence.
3. **Browser and accessibility hardening pass** — recipient-side messaging, keyboard-only journey,
   axe scan, 320/768/1440 layouts, one non-Chromium engine.
4. **AI r3** — obtain release authorization, add a real-provider smoke/eval with a cost cap, and remove
   all "AI verified" ambiguity from the docs.
5. **External delivery and payments** — M-Pesa sandbox acceptance and one real SMS/email path, or an
   explicit "not offered in pilot" product decision.
6. **Data completion** — a school-facing way to correct missing grades/guardian phones for learners
   imported before the fix; per-learner deletion workflow before any real learner data.
7. **Documentation guard** — CI check that rejects withdrawn claims and stale test/migration counts.

## 7. Approval gate

Sprint 2 stops here. No commit, push, deployment, migration against a shared database or destructive
Git action has been performed. The founder is asked to:

- approve or reject the import fix and the V22 migration,
- approve the documentation corrections (especially the withdrawal of pilot-ready status),
- authorise the Sprint 3 commitment of the baseline and the PG target-version gate,
- decide whether the UI refresh-latency item is fixed before the next demonstration.

**Nothing further will be changed until that approval is given.**
