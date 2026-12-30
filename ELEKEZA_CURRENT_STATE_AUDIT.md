# ELEKEZA — CURRENT STATE AUDIT

**Date:** 14 December 2026
**Scope:** repository baseline, verification suites, build state, documentation state
**Method:** inspect the working tree, then run the suites. No product code was changed.
**Classification vocabulary:** VERIFIED WORKING · VERIFIED INCOMPLETE · VERIFIED BROKEN ·
NOT IMPLEMENTED · NOT TESTED · BLOCKED BY EXTERNAL DEPENDENCY

---

## 1. Summary

The codebase is substantial, compiles, and its automated suites pass. The repository is **not**
in a clean, release-traceable state: the working tree contains 304 uncommitted changes, including
266 deleted tracked files and a new documentation set that is **untracked**. `README.md` is not in
the HEAD commit at all.

Installed code is therefore ahead of what is committed, and a careless reset or checkout would
destroy the current documentation and any uncommitted work. Nothing was committed, reset, cleaned
or pushed during this audit.

| Question | Answer |
|---|---|
| Does the backend build and test? | **Yes** — 433 tests, 0 failures, 0 errors, 0 skipped. |
| Does the frontend typecheck, test and build? | **Yes** — `tsc` exit 0, Vitest 101/101, production build exit 0. |
| Does the AI service start and test? | **Yes** — starts, `/health` 200, 603 tests pass (58 deselected live tests). |
| Is a real AI model reachable? | **No** — no provider key. Blocked by external dependency. |
| Is the database verified on PostgreSQL? | **Not in this audit** — suites run on H2. PostgreSQL migration gate not re-run. |
| Is the working tree clean? | **No** — see §2. |
| Is the repository pilot-ready? | **Not on this evidence.** Code is broadly working; traceability, data, and credential-gated paths are not. |

---

## 2. Git state (verified)

| Item | Observed |
|---|---|
| Branch | `consolidation/2026-11-19` |
| HEAD | `6247791` — `chore(docs): archive loose audit files, flatten small folders, delete root logs` |
| Ahead of `origin/consolidation/2026-11-19` | 8 commits |
| Working-tree changes | **304** |
| — deleted, unstaged (` D`) | **266** |
| — modified, unstaged (` M`) | 9 |
| — added, staged (`A `) | 9 |
| — untracked (`??`) | 20 |
| Stashes | none |

**Critical detail.** `git cat-file -e HEAD:README.md` fails: the root `README.md` exists on disk but
is **not in HEAD**. The maintained eight-file documentation set (`README.md`,
`docs/PRODUCT.md`, `docs/ARCHITECTURE.md`, `docs/DATA-AND-API.md`,
`docs/SECURITY-AND-PRIVACY.md`, `docs/ACCESSIBILITY-AND-LEARNING.md`,
`docs/DEVELOPMENT-AND-OPERATIONS.md`, `docs/ROADMAP-AND-RELEASE.md`) is partly untracked or
present only in the working tree. HEAD still carries the pre-consolidation documents that the
working tree deletes.

Consequences:

- A `git checkout .`, `git reset --hard` or fresh clone produces a **different repository** from
  the one that was audited and from the one that runs on this machine.
- The deletion set is unstaged, so it is easy to commit accidentally or discard accidentally.
- Reviewers cannot see the current documentation in a diff against a branch until it is staged
  deliberately.

**Do not fix this without owner approval.** Recommended sequence (not performed): review the
deletion list, stage the current documentation set and the intentional deletions, commit with a
clear message, then push deliberately. Until then, treat the working tree as the only copy of the
current docs and take a backup.

---

## 3. Repository inventory

| Area | Measured |
|---|---|
| Backend | 46 `@RestController` classes, 190 request mappings, 66 test classes, Flyway V1–V21 |
| Backend package domains | auth, institution, learner, content, quiz, exam, assignments, attendance, finance, payments, personalization, accessibility, guardian, privacy, analytics, mastery, tutor, support, timetable, curriculum, devices, billing, notification, calendar, teacher, waitlist, common/ai |
| Database | 61 `CREATE TABLE` statements across 21 migrations; schema owner is Flyway (`ddl-auto: validate` in prod) |
| Frontend | Next.js 16 App Router; 62 `page.tsx` files; feature folders for every domain; 63 route entries in the production build output |
| AI service | FastAPI with 4 routers (`/ai/simplify`, `/ai/quiz`, `/ai/process`, `/ai/tutor`); 4-stage pipeline; 4 provider adapters; 21 test modules |
| CSV data | Import: 1 upload endpoint, 8-column template. Export: none. **0 `.csv` files in the repository.** |
| Infrastructure | Docker Compose (6 services), nginx + TLS override, Render blueprint, Netlify config, CI workflow |
| Documentation | 9 top-level `docs/*.md` files plus `docs/audit`, `docs/security`, `docs/engineering`, `docs/compliance`, `docs/commercial` subfolders |
| Deployment config | `render.yaml` (backend + AI, paid `standard` plan), Netlify for frontend, `docker-compose.yml` |
| Secrets in tree | Only `.env.example` templates with placeholders. No live secrets found in inspected files. Committed demo password hashes exist in `V2__seed_demo.sql` (gated). |

Environment used for this audit: Windows, Git Bash, OpenJDK 21.0.9, Node 24.19.0, Python 3.14.4
(project venv), no Docker daemon, no real AI key, no PostgreSQL migration run.

---

## 4. Verification suites — actual results

All commands were run on 14 December 2026. The raw logs are in the temporary folder of the
audit machine, not committed.

| # | Suite | Command | Result |
|---|---|---|---|
| 1 | Backend tests | `cd backend && ./gradlew cleanTest test --console=plain` | **PASS — 433 tests, 66 classes, 0 failures, 0 errors, 0 skipped** (6 m 54 s) |
| 2 | Frontend typecheck | `cd frontend && npx tsc --noEmit` | **PASS — exit 0** |
| 3 | Frontend unit tests | `npx vitest run` | **PASS — 101/101 tests, 14 files** |
| 4 | Frontend production build | `NEXT_PUBLIC_API_URL=http://localhost:8085 npm run build` | **PASS — exit 0**, 63 route entries emitted |
| 5 | AI unit/integration | boot `uvicorn main:app --port 8000` with a dummy key, then `pytest tests -m "not live and not live_full"` | **PASS — 603 passed, 58 deselected** (2 m 05 s) |
| 6 | AI liveness | `GET /health` on the running service | **PASS — 200 `{"status":"ok"}`** |
| 7 | AI auth fail-closed | `GET /docs` and `POST /ai/simplify/text` with no key | **PASS — 401 in both cases** |
| 8 | AI honest failure | `POST /ai/simplify/text` with a valid internal key and an invalid provider key | **PASS — 422 `SCHEMA_INVALID`, `retried:true`, learner-safe message, no fabricated lesson** |
| 9 | Dev boot | `./gradlew bootRun --args='--spring.profiles.active=dev'` | **PASS — `/actuator/health` 200 after ~80 s** |
| 10 | Live demo smoke | `bash scripts/audit-2026-12-smoke.sh` | **19 pass, 1 fail** — every demo login and role read worked except the README `superadmin@elekeza.app` account |
| 11 | Live journey probes | `bash scripts/audit-2026-12-journeys.sh` | **25 pass, 0 fail** — includes CSV import 10/10 and school registration 201 |

**A note on the first backend run.** `./gradlew test` reported `BUILD SUCCESSFUL` with
`test UP-TO-DATE`, meaning it executed nothing. It was re-run with `cleanTest`, which executed all
433 tests. A green Gradle exit is not evidence that tests ran.

**A note on the first AI run.** Without a server on port 8000, 31 tests in `test_edge_cases.py`
failed instantly on connection. They call a live HTTP server and carry no pytest marker. With the
server running, all 603 pass. This is a test-topology defect, not a product defect (see
`ELEKEZA_AI_READINESS_REPORT.md`).

---

## 5. What is verified working

- Backend compile, unit and integration tests (433/433), including tenancy, guardian revocation,
  quiz scoring, payments idempotency, privacy consent/erasure/retention, config integrity.
- Frontend typecheck, unit tests, production build, route access map, PWA build.
- AI service boot, health, internal-key fail-closed authentication, honest provider failure.
- Dev demonstration boot with seeded synthetic accounts.
- Live role reads for learner, teacher, guardian, school admin and platform admin.
- Live authorization denials: learner → institution roster 403, learner → guardian wards 403,
  guardian → institution roster 403, teacher → platform institution list 403, anonymous → 401.
- Live CSV learner import: 10 synthetic rows, 10 created, 0 failed.
- Live school registration: 201, and the new school administrator could log in.
- Live staff creation: 201, one-time temporary password returned once.

## 6. What is not verified

| Area | State | Why |
|---|---|---|
| Fresh PostgreSQL 16 migration + Hibernate validate | **NOT TESTED** | No PostgreSQL gate was run in this audit; suites use H2 in PostgreSQL mode |
| Real LLM provider output | **BLOCKED BY EXTERNAL DEPENDENCY** | No `AI_API_KEY` |
| Backend → real AI service round trip | **NOT TESTED** | Dev profile uses the deterministic mock AI client |
| Browser journeys / Playwright E2E | **NOT TESTED** | Not run in this audit |
| Text-to-speech | **NOT TESTED** | Browser Web Speech API; no browser run |
| SMS, email delivery, M-Pesa, R2 storage | **BLOCKED BY EXTERNAL DEPENDENCY** | Mock providers by default; no credentials |
| Backup and restore drill | **NOT TESTED** | Script exists; not executed |
| Docker Compose stack and TLS | **NOT TESTED** | Docker daemon not running |
| Android / Capacitor build | **NOT TESTED** | No Android SDK/emulator |
| Production deploy (Render/Netlify) | **NOT TESTED** | Not authorised; no deploy performed |

---

## 7. Findings register

| ID | Finding | Classification |
|---|---|---|
| CS-01 | Backend test suite passes 433/433 | VERIFIED WORKING |
| CS-02 | Frontend typecheck, unit tests and production build pass | VERIFIED WORKING |
| CS-03 | AI service starts and its test suite passes 603/603 | VERIFIED WORKING |
| CS-04 | AI internal auth is fail-closed | VERIFIED WORKING |
| CS-05 | Working tree has 304 uncommitted changes; `README.md` is not in HEAD | VERIFIED BROKEN (traceability) |
| CS-06 | 266 tracked files are deleted in the working tree but not staged | VERIFIED BROKEN (traceability) |
| CS-07 | README claims a `superadmin@elekeza.app` dev login; the dev profile does not create it (401) | VERIFIED BROKEN |
| CS-08 | Docs state `POST /api/auth/csrf`; the endpoint is `GET` (405 on POST) | VERIFIED BROKEN (documentation) |
| CS-09 | Docs rate EL-F-007 (`no class-creation API`) as open; class creation exists and is wired in the UI | VERIFIED BROKEN (documentation) |
| CS-10 | Docs rate EL-NEW-02 (messaging stored sender-only) as open; the code addresses it, with tests | VERIFIED BROKEN (documentation) |
| CS-11 | 31 AI tests require a live server on port 8000 but carry no marker | VERIFIED INCOMPLETE |
| CS-12 | Fresh-database PostgreSQL migration gate for this HEAD | NOT TESTED |
| CS-13 | Playwright E2E suite | NOT TESTED |
| CS-14 | `PORT` environment variable is ignored by the backend | VERIFIED INCOMPLETE (latent config trap) |

---

## 8. Changes made in this audit

No product code, configuration, dependency or existing document was changed.

Added (additive only):

| Path | Reason |
|---|---|
| `demo-data/synthetic-learners.csv` | Clearly labelled synthetic cohort for the import workflow |
| `demo-data/README.md` | Labels the data as fictional and states its limits |
| `scripts/audit-2026-12-smoke.sh` | Reproducible demo-account and role smoke test |
| `scripts/audit-2026-12-journeys.sh` | Reproducible journey probes across all five roles |
| `ELEKEZA_*.md` (7 reports) | The deliverables of this assignment |

Verification of the additions: the two scripts were executed against the dev boot with the results
in §4. They are additive; they change no application behaviour.

---

## 9. Recommended order of work

1. **Freeze and back up the working tree.** Copy it aside before any Git operation.
2. **Review and commit the consolidation** (owner approval required). Never reset.
3. **Close the traceability gap** before adding features; otherwise releases cannot be reproduced.
4. Run the PostgreSQL 16 migration gate and the Playwright suite as the next verification step.
5. Correct the four documentation defects (CS-07, CS-08, CS-09, CS-10) in one small documentation
   commit after the founder approves the wording.
