# 01 — MASTER BASELINE (2026-12-04)

> Evidence gathered on the audit host on 2026-12-04. Commands and raw logs live in
> `artifacts/audit-2026-12/`. This document records what was **observed**, and marks
> explicitly what was inherited from earlier audits rather than re-verified.

## 1. Repository and Git integrity

| Item | Observed value |
|---|---|
| Repository root | `C:/Users/thrillerpark/Desktop/Flagship Projects/Elekeza` |
| Current branch | `consolidation/2026-11-19` |
| HEAD | `6247791` — "chore(docs): archive loose audit files, flatten small folders, delete root logs" (2026-12-02) |
| Commit count (HEAD) | 253 |
| Stashes | none |
| Local branches | 21 |
| Remote-tracking branches | 20 (`origin/HEAD → origin/staging`) |

### Working tree — uncommitted work that MUST be preserved

`git status --porcelain` = **276 entries**:

| State | Count | Interpretation |
|---|---|---|
| Deleted (` D`) | 266 | Deliberate, uncommitted documentation consolidation. The active doc set is the 8-file set in `README.md` §6; the 266 deletions are the superseded originals (recoverable from Git history at `6247791`). |
| Modified (` M`) | 4 | `backend/.../teacher/TeacherController.kt`, `docs/ARCHITECTURE.md`, `docs/PRODUCT.md`, `release-evidence/integration-matrix.md` |
| Untracked (`??`) | 6 | `README.md` + `docs/{ACCESSIBILITY-AND-LEARNING,DATA-AND-API,DEVELOPMENT-AND-OPERATIONS,ROADMAP-AND-RELEASE,SECURITY-AND-PRIVACY}.md` |

**Nothing was staged, committed, reset, checked out or discarded during this audit.**

### The `TeacherController.kt` working-tree change is a real fix

The uncommitted diff replaces an existence check that only suppressed insert when an
*active* link existed with a lookup over all links for the pair, reactivating a revoked
row instead of inserting a duplicate. A duplicate active row breaks the single-result
lifecycle query and turns a guardian consent request into a 500. This change is
**verified good** (§5) and is the fix for the previously failing
`GuardianRevocationAuthorizationTest` re-link case.

### Historical lineages

The three named lineages are all still present as branches:
`main`/`develop`; consolidation lineage at `baed7f4`; staging lineage branch
`backup/staging-orphan-3d8c738` (commit `3d8c738`), plus
`backup/develop-pre-consolidation`, `backup/main-mvp-21512cb`,
`backup/pre-staging-reconciliation-20260926`, and `integration/staging-reconciliation`.
These are historical references only; **no merge, rebase or deletion was performed.**

## 2. Technology stack — as actually implemented

| Component | Expected | Actual (verified) | Note |
|---|---|---|---|
| Frontend | Next.js | Next.js 16 App Router, React 19, TypeScript, Tailwind 3, `next-pwa` | Build must run `--webpack` (Turbopack rejected a BOM in `globals.css`) |
| Backend | Kotlin / Spring Boot | Kotlin, Spring Boot 3.2.4, Gradle wrapper 8.14.4 | JDK 21 on this host; `build.gradle.kts` targets 17 |
| AI services | Python / FastAPI | Python + FastAPI, 4-stage pipeline, 4 providers | `.venv` on this host is Python 3.14 |
| Database | PostgreSQL | PostgreSQL **15.17** locally (prod target is 16) | **PG 16 is not installed on this host** — see Blocker B-01 |
| Migrations | Flyway | Flyway, `db/migration` V1–V21 (21 files) | Verified 21/21 on real PostgreSQL |
| Mobile | Kotlin Android app | **Capacitor 8 WebView shell** (`frontend/android`) | Not a native Kotlin application — see Discrepancy X-01 |
| Payments | M-Pesa | `MpesaGateway` / `MpesaController` / `MpesaPaymentListener` | Mock mode; live blocked on credentials |
| Infra | Existing architecture | Docker Compose + Render (backend, AI) + Netlify (frontend) | `render.yaml`, `frontend/netlify.toml`, `docker-compose.yml` |

### Ports — actual configuration, not historical assumption

| Service | Documented historically | Actual finding |
|---|---|---|
| Backend | 8097 | **No `server.port` is configured anywhere.** The app binds Spring's default **8080** and ignores the `PORT` environment variable. `render.yaml` sets `PORT: 8080`, which happens to match, so Render routing works — but the variable is decorative. Verified empirically (see D-04). |
| AI service | 8001 | Defaults to 8000 (`uvicorn main:app --port 8000`, Docker `:8000`). |
| Frontend | 3100 | Next.js default 3000 for `next dev`; E2E uses 3100 (`E2E_FRONTEND_PORT`). |

## 3. Implementation inventory (counted, not estimated)

| Surface | Count | Method |
|---|---|---|
| Backend controllers | 41 | `find backend/src/main -name '*Controller.kt'` |
| Backend endpoint mappings | 190 | `@Get/Post/Put/Delete/PatchMapping` occurrences |
| Backend test classes | 65 | `backend/src/test/**/*.kt` |
| Backend `@Test` annotations | 453 | Includes parameterized cases; executed total is 432 (see §5) |
| Flyway migrations | 21 (V1–V21) | `backend/src/main/resources/db/migration` |
| Public schema tables (after migrate) | 62 | `information_schema.tables` on a freshly migrated PG |
| Frontend route pages | 62 `page.tsx`; **69 routes** in the build output | `next build` route table |
| Frontend feature folders | 23 | `frontend/src/features` |
| Frontend Vitest files | 14 | `*.test.ts*` |
| Playwright E2E specs | 9 | `frontend/e2e/*.spec.ts` |
| AI test modules | 19 files / 454 `def test_` | `ai-elewa/tests` |

### Domain packages (backend)

`accessibility, analytics, assignments, attendance, auth, billing, calendar, common(ai, events),
config(seed), content, curriculum, devices, exam, finance, guardian, institution, learner, mastery,
notification, payments, personalization, privacy, quiz, security, support, teacher, timetable,
tutor, waitlist`.

## 4. Configuration inventory

- Base: `application.yaml`; profiles: `application-{dev,test,docker,prod}.y*ml`.
- `.env.example` (root), `ai-elewa/.env.example`; real `.env` files are git-ignored and were
  **not read** during this audit.
- `render.yaml` — backend + AI, `sync: false` secrets, `autoDeploy: false`.
- `.github/workflows/ci.yml` — 4 jobs (backend, frontend, e2e, ai-elewa).
- `scripts/`: `db-backup.sh`, `db-restore-drill.sh`, `staging-gate.sh`, `reset-preview.sh`.

Required production variables (fail-fast): `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`,
`AI_INTERNAL_SECRET`, `CORS_ALLOWED_ORIGINS`, `FRONTEND_URL`.

## 5. Verified test baseline (2026-12-04)

Raw logs: `artifacts/audit-2026-12/`.

| Suite | Command | Result |
|---|---|---|
| Backend | `GRADLE_USER_HOME=.gradle-home ./gradlew cleanTest test --continue` | **BUILD SUCCESSFUL — 432 tests, 0 failures, 0 errors, 0 skipped** (65 suites, 11m36s) |
| Backend (guardian revocation, re-run in isolation) | `./gradlew test --tests "*GuardianRevocationAuthorizationTest*"` | **13/13 pass** |
| Backend (config integrity, new) | `./gradlew test --tests "*ApplicationConfigIntegrityTest*"` | **1/1 pass** |
| Frontend typecheck | `npx tsc --noEmit` | **exit 0** |
| Frontend unit | `npx vitest run` | **101/101 pass**, 14 files |
| Frontend build | `NEXT_PUBLIC_API_URL=... npx next build --webpack` | **exit 0**, 69 routes |
| AI service | `uvicorn main:app --port 8000` then `pytest tests -m "not live and not live_full"` | **603 passed, 58 deselected** |
| Migrations (fresh DB) | prod profile boot against empty PostgreSQL | **21/21 applied**, Hibernate `validate` passed |
| Playwright E2E (9 specs) | — | **NOT RUN** (requires full stack + browsers); reported as a gap, not a pass |

> **Counting note.** An earlier audit recorded 410 backend / 606 AI / 84 frontend / 52 E2E.
> Current actuals are 432 backend, 603 AI (58 deselected), 101 frontend. E2E was not executed
> in this audit and no count is claimed.

### Two invocation traps found (both were my own first attempts — worth recording)

1. `./gradlew test` reported `BUILD SUCCESSFUL` with `> Task :test UP-TO-DATE` **without running
   any test**. Only `cleanTest test` executes the suite. A green Gradle exit is not evidence.
2. `pytest tests -m "not live"` **overrides** `pytest.ini`'s `addopts = -m "not live_full"`, so it
   pulls in the 55 provider-dependent `live_full` tests. The first AI run showed 86 failures that
   were **entirely invocation error** (55 live_full + 31 live-server tests with no server running).
   With the service up and the correct expression, the suite is green.

## 6. Working-tree changes made during this audit

See `04_DEFECT_AND_REPAIR_REGISTER.md`. Files touched:

- `backend/src/main/resources/application-prod.yaml` — duplicate key removed (P0).
- `backend/src/test/kotlin/com/elekeza/backend/config/ApplicationConfigIntegrityTest.kt` — new regression test.
- `README.md`, `docs/DEVELOPMENT-AND-OPERATIONS.md` — corrected AI test command.
- `artifacts/audit-2026-12/` — raw evidence logs and a duplicate-key checker script (new, untracked).
