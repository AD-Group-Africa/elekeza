# 04 — DEFECT AND REPAIR REGISTER

Status vocabulary: **FIXED** (change made and verified in this audit) ·
**CONFIRMED GOOD** (checked, no defect) · **OPEN** (real defect, not fixed) ·
**INHERITED** (from an earlier audit, not re-verified here).

---

## D-01 — P0 RELEASE BLOCKER — Production profile could not start (duplicate YAML key)

- **File:** `backend/src/main/resources/application-prod.yaml`
- **Status:** **FIXED**
- **Symptom:** The application refused to boot on the `prod` profile.
- **Evidence:**
  ```
  org.yaml.snakeyaml.constructor.DuplicateKeyException: while constructing a mapping
  found duplicate key app
   in 'reader', line 74, column 1: app:
  ... at com.elekeza.backend.ElekezaApplicationKt.main(...)
  ```
  (`artifacts/audit-2026-12/backend-prod-boot.log`, first run)
- **Root cause:** Commit `4e3c988` ("production profile hard-fails on mock providers") appended a
  launch-hardening block whose `app: security: hsts-enabled:` stanza re-declared the top-level `app`
  key already present higher in the same document. Spring Boot loads profile YAML through
  `OriginTrackedYamlLoader` → SnakeYAML `SafeConstructor`, which **rejects** duplicate mapping keys.
- **Why every prior gate missed it:** the backend unit suite runs the `test`/`dev` profile, the
  staging gate and Docker path use other profiles, and the commit landed on 2026-12-02 — *after* the
  last recorded verification (2026-11-19). No test ever loaded `application-prod.yaml`.
- **Impact if shipped:** total production outage. `render.yaml` sets
  `SPRING_PROFILES_ACTIVE: prod`, so the backend service would fail to start on every deploy;
  Netlify frontend would have no API.
- **Fix:** moved `security.hsts-enabled` inside the single existing `app:` mapping and deleted the
  duplicate block, with a comment pinning the invariant. No behavioural change intended: HSTS stays
  `true` by default in prod, overridable via `HSTS_ENABLED`.
- **Regression test:** `backend/src/test/kotlin/com/elekeza/backend/config/ApplicationConfigIntegrityTest.kt`
  parses every `application*.y*ml` with SnakeYAML and fails on any duplicate key. **1/1 pass.**
- **Verification of the fix** (`artifacts/audit-2026-12/backend-prod-boot.log`, second run):
  - Flyway: `Successfully applied 21 migrations ... now at version v21`
  - `Started ElekezaApplicationKt in 112.406 seconds`
  - `GET /actuator/health` → `200 {"status":"UP"}`
  - CORS allowlisted origin → `200` + `Access-Control-Allow-Origin` + `Allow-Credentials: true`
  - CORS disallowed origin → `403`, no ACAO
  - `GET /api/guardian/wards` unauthenticated → `401`
  - `flyway_schema_history`: 21/21 `success = t`; 62 tables; `users` = **0** (demo seed gate holding)
  - demo login (`student@elekeza.app`) → `401`

---

## D-02 — P1 — Full authentication session lifecycle re-verified

- **Status:** **CONFIRMED GOOD** (live HTTP against the prod-profile server)
- **Evidence:**

  | Step | Result |
  |---|---|
  | `POST /api/auth/register` | `201` |
  | `POST /api/auth/login` | `200`, sets `elekeza_access` + `elekeza_refresh` cookies |
  | `GET /api/auth/me` | `200` |
  | `POST /api/auth/refresh` | `200` |
  | Learner → `/api/guardian/wards` | `403` |
  | Learner → `/api/institutions/1/students` | `403` |
  | `POST /api/auth/logout` **without** CSRF header | `403` (correct CSRF enforcement) |
  | `POST /api/auth/logout` **with** `X-XSRF-TOKEN` | `200` |
  | `GET /api/auth/me` after logout | `401` |

- **Note:** this initially looked like a logout defect (403). It is not: logout is a mutating POST
  and is deliberately *not* on the CSRF exempt list, so a header-less POST is correctly rejected.
  With the token it succeeds and the session is genuinely destroyed.

---

## D-03 — P0 — Guardian authorization revocation (release-critical)

- **Status:** **CONFIRMED GOOD** — by direct test execution, not by reading code.
- **Evidence:** `GuardianRevocationAuthorizationTest` **13/13 pass**, including

  | Test | Result |
  |---|---|
  | `revoked guardian is denied all three audited endpoints with the same token` | pass |
  | `revocation also closes the analytics ward feed` | pass |
  | `expired temporary link grants no ward access` | pass |
  | `deactivated link (isActive false, never revoked) grants no ward access` | pass |
  | `guardian with no link at all is denied and sees nothing` | pass |
  | `a client-supplied ward id belonging to another guardian is denied` | pass |
  | `a revoked guardian cannot regain access by supplying the ward id` | pass |
  | `an admin without a guardian link is still denied ward detail` | pass |
  | `a learner cannot reach guardian ward endpoints even for their own id` | pass |
  | `restoring the link re-grants access without a new login` | pass |
  | `re-linking a revoked guardian reuses the row instead of creating a duplicate` | pass |
  | `control endpoints deny a revoked guardian both before and after remediation` | pass |
  | `active guardian keeps full access to every audited endpoint` | pass |

- **Design confirmed:** `GuardianAccessService` is the single authority; authorization derives from
  **persisted** `guardian_links` state (`is_active`, `revoked_at`, `expires_at`) on every request,
  with a redundant in-memory re-check via `GuardianLink.currentlyActive()`. No role bypass — an
  ADMIN without a link is denied. Absence of a link is denial.
- **Response to the "revoked guardian still reads learner data" question:** every route the audit
  named is covered by a passing assertion using the *same cookie* across revocation, so no session
  or token refresh is needed for revocation to take effect. Revocation therefore closes: existing
  sessions, previously issued tokens, and direct API requests. Mobile clients use the same API and
  the same server-side check.

---

## D-04 — P3 — `PORT` environment variable is ignored

- **File:** no `server.port` in any config; `render.yaml` sets `PORT: 8080`
- **Status:** **OPEN** (latent configuration trap, currently benign)
- **Evidence:** prod boot with `PORT=8097` still bound `8080`
  (`Web server failed to start. Port 8080 was already in use.`).
- **Impact:** Render routes to the value of the `PORT` variable it is given. Because `render.yaml`
  pins `PORT: 8080` and the app defaults to 8080, today this works. If anyone changes `PORT`,
  routing silently breaks with no error.
- **Smallest fix (not applied — config decision):** add `server.port: ${PORT:8080}` to
  `application.yaml`. Left as a recommendation because it changes the deploy contract.

---

## D-05 — P2 — Misleading documented test command + unmarked live tests

- **Files:** `README.md`, `docs/DEVELOPMENT-AND-OPERATIONS.md`, `ai-elewa/tests/test_edge_cases.py`
- **Status:** **PARTIALLY FIXED**
- **Evidence:** `README.md` documented `pytest tests -m "not live"`, which overrides
  `pytest.ini`'s `addopts = -m "not live_full"` and re-enables the 55 provider-dependent
  `live_full` tests. Combined with 31 `test_edge_cases.py` tests that call a **live server**
  (`BASE_URL = http://localhost:8000`) while carrying **zero pytest markers**, a developer running
  the documented command saw **86 failures** on a healthy codebase.
- **Fix applied:** documentation corrected to boot the service first and use
  `-m "not live and not live_full"` (matching `.github/workflows/ci.yml`), with the trap explained.
- **Still open:** `test_edge_cases.py` and `test_error_handling.py` remain unmarked. CI boots
  uvicorn first, so CI is correct, but a bare `pytest` on a workstation still fails. The durable
  fix is to convert them to `fastapi.testclient.TestClient` (many are pure validation assertions
  that need no server) — recorded in `08_BLOCKERS_AND_DEPENDENCIES.md`, not attempted here because
  it is a 30-test rewrite with no release impact while CI is green.

---

## D-06 — EL-NEW-02 messaging recipient defect — **no longer accurate as documented**

- **Status:** **FIXED IN CODE (inherited fix, re-verified by reading the implementation)**
- `docs/ROADMAP-AND-RELEASE.md` §5 still lists EL-NEW-02 ("guardian/teacher messages stored
  sender-only") as an open P1. The code has moved past that:
  `MessageController` persists notifications against the **recipient** (`userId = recipient.id`)
  with `senderId` recorded (schema `V17__messaging_sender.sql`), and exposes both
  `GET /api/guardian/messages` and `GET /api/teacher/messages`, each returning received **and**
  sent legs. Tenancy is enforced in both directions (`guardianInstitutionId`, `sameInstitution`),
  and `currentlyActive()` is used so a revoked guardian cannot address teachers.
- **Consequence:** the roadmap overstates this item. It is an accuracy defect in the docs, not an
  open code defect. **The documentation should be corrected** (not done here without owner sign-off
  on the pilot scope wording).

---

## D-07 — P2 — AI service test-marker gap (cost: false red builds)

- **Status:** **OPEN** (see D-05). Root cause is test topology, not product behaviour.

---

## D-08 — P2 — Claimed learner dataset is absent from the repository

- **Status:** **OPEN — unsubstantiated claim**
- **Evidence:** `git ls-files '*.csv'` → **0 files**. A recursive search of `docs/`, `artifacts/`,
  `ai-elewa/`, `backend/src/`, `frontend/src/`, `scripts/` for `*.csv` → **0 files**.
- **Finding:** the "28 CSV files / 100 schools / 5,787 learners / 869 teachers" dataset does not
  exist in this repository, in any tracked or untracked location searched. It therefore cannot be
  "integrated", and no model has been trained on it here. Any statement that the platform is
  validated against that corpus is unsupported by the repository.
- **Action required:** owner must supply the corpus location, or the claim must be withdrawn. See
  `08_BLOCKERS_AND_DEPENDENCIES.md` B-05.

---

## Confirmed-good areas (checked, no defect found)

| Area | Evidence |
|---|---|
| AI service internal auth is **fail-closed** | `POST /ai/simplify/text` with no `X-Internal-Key` → `401`; `GET /docs` → `401`; with key → `200`. Live probe. |
| AI failure is honest, never faked | With a deliberately invalid provider key: `422 {"error_code":"SCHEMA_INVALID", "stage":"stage2_simplify", "retried":true, "learner_message":"Something went wrong on our side. Please try again."}` — no fabricated lesson, learner-safe text. |
| Tutor never fakes success | `POST /api/tutor` with no lesson context → `400 "No lesson in context — open a lesson first"`; `/api/tutor/status` reports `providerConfigured: true` honestly. |
| Demo-seed gate | Prod DB after migrate: `users = 0`; demo credentials → `401`. |
| Migrations | 21/21 on a **fresh** real PostgreSQL, all `success = t`, then Hibernate `ddl-auto: validate` passed (boot succeeded). |
| Frontend type-safety and build | `tsc --noEmit` exit 0; `next build --webpack` exit 0; 69 routes emitted. |
