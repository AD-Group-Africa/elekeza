# ELEKEZA — REMEDIATION ROADMAP

**Audit date:** 23 November 2026 · **Baseline:** `consolidation/2026-11-19` @ `fa6e7aa` + 11 uncommitted paths

**Sequencing rule:** P0 items are *stop-the-line*: they either expose a child's record to someone who should no longer see it, or they make the deployable artefact not work. Nothing else ships before them. P1 items are required before a real school's data enters the system. P2/P3 are quality and hygiene and can run in parallel afterwards.

Effort is working time for one engineer already familiar with the codebase, including the test that proves the fix.

---

## Phase 0 — Stop the line (same day, ~4 hours)

### R-01 · Enforce guardian-link lifecycle on the three leaking endpoints *(P0 — High)*

**Why:** A revoked or expired guardian still receives the ward's progress, scores, SNE classification, support profile and full reports. Reproduced live (`ELEKEZA_SECURITY_AUDIT.md` §3). This is the only *confirmed functional defect* in the product.

**Change:**

| File | Line | Replace |
|---|---|---|
| `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianWardDetailController.kt` | 26 | `findAll().firstOrNull { … }` → `findAll().firstOrNull { it.guardianId == guardian.id && it.learnerId == id && it.currentlyActive() }` |
| `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianReportsController.kt` | 28 | add `&& it.currentlyActive()` |
| `backend/src/main/kotlin/com/elekeza/backend/personalization/PersonalizationService.kt` | 235 | add `&& it.currentlyActive()` |

**Acceptance evidence (all four must be attached):**

1. New test in `GuardianLinkLifecycleTest`: revoke → `GET /api/guardian/wards/{id}` returns **403**, `GET /api/guardian/reports` returns **[]**, `GET /api/guardian/wards/{id}/learning-support` returns **403**; restore → all return 200.
2. Reproduce the live script from `ELEKEZA_TEST_EVIDENCE.md` §8.2 and show 403 instead of 200 for all three.
3. `./gradlew cleanTest test` → 0 failures, test count 417 → ≥420.
4. `npx playwright test` → 52/52 still green.

**Note:** while touching these, replace `findAll()` with the indexed `findByGuardianId(...)` in the same three places — this removes a full-table read from an authorization path (SEC-12) at no extra cost.

---

### R-02 · Make the frontend container honour `NEXT_PUBLIC_API_URL` *(P0 — High)*

**Why:** `frontend/Dockerfile` declares no `ARG`, so Compose's build arg is silently discarded and `next build` bakes a `localhost` proxy target from `.env.local` (VERIFIED — the generated manifest contains `http://localhost:8097/api/:path*`). The container cannot reach the backend. Every `/api` call would 502.

**Change:**

```dockerfile
# frontend/Dockerfile, in the build stage, before RUN npm run build
ARG NEXT_PUBLIC_API_URL
ENV NEXT_PUBLIC_API_URL=$NEXT_PUBLIC_API_URL
```

and add to `frontend/.dockerignore`:

```
.env
.env.*
```

**Acceptance evidence:**

1. `docker compose build frontend` succeeds.
2. `docker compose up -d backend frontend` then `curl -s http://localhost:3000/api/auth/csrf` returns a token (proves the proxy reaches the backend).
3. `python -c "…routes-manifest.json…"` shows the destination is the backend service URL, not `localhost`.
4. `grep -r 8097 .next` → no match.

---

### R-03 · Commit and push the working tree *(P0 — loss prevention)*

**Why:** 5 modified + 7 untracked files (the privacy UI, Dockerfile hardening, `.dockerignore`) exist on one disk, in a repository whose remote is the only backup. A `git clean` or a disk failure loses work that already passes typecheck, lint, build and 52 E2E tests.

**Change:** commit on `consolidation/2026-11-19` (or a short `fix/` branch), then push. No history rewrite.

**Acceptance evidence:** `git status --porcelain` returns empty; `git log origin/consolidation/2026-11-19 -1` shows the new commit.

**Constraint:** this audit did not make the commit — the terms prohibit it. This is the first human action of the remediation.

---

### R-04 · Owner decision: repoint the remote branches *(P0 — owner only)*

**Why:** `origin/main` (50 commits, April) and `origin/staging` (2 commits, September) share **no ancestry** with the release candidate, and GitHub's default branch is the staging orphan (`ELEKEZA_GIT_LINEAGE_AUDIT.md` §1). Anyone cloning gets code unrelated to the product.

**Change (irreversible on a shared remote — owner approval required):**

```bash
git tag orphan/staging-3d8c738 origin/staging        # preserve for forensics
git tag orphan/main-a86e128 origin/main
git push origin fa6e7aa:main --force-with-lease       # only after R-01..R-03 are committed
# then: GitHub → Settings → Branches → default = main
```

**Acceptance evidence:** `git merge-base origin/main consolidation/2026-11-19` returns a commit (not empty); `git rev-list --count origin/main` ≥ 245; GitHub default branch shown as `main`.

**Do not** attempt `git merge` between these histories — with no merge base it produces a 300-file conflict or a `--allow-unrelated-histories` mess.

---

## Phase 1 — Before a real school's data (1–3 days)

### R-05 · Give CI the branch that matters *(P1)*

**Why:** `.github/workflows/ci.yml` triggers only on `main`/`release/**` pushes and PRs. The complete product lives on `consolidation/2026-11-19`, whose every green result is a local run on one Windows machine.

**Change:** add `consolidation/**` (or `'**'`) to `on.push.branches`; delete or clearly demote `.gitlab-ci.yml` (it deploys over SSH to `elekeza.app` — a second, conflicting deploy path).

**Acceptance evidence:** a push to the branch produces a green 4-job run; the run URL is attached.

---

### R-06 · Prove the production database path *(P1)*

**Why:** 21 Flyway migrations have never run on PostgreSQL 16 in this audit; every executed test used H2. `jsonb` columns, unique/partial indexes and `timestamptz` behaviour are only proven by real PG.

**Change:** no code change — run the existing gate.

```bash
docker run -d --name ek-pg16 -e POSTGRES_PASSWORD=… -p 55432:5432 postgres:16-alpine
DB_URL=jdbc:postgresql://localhost:55432/postgres DB_USER=postgres DB_PASSWORD=… \
JWT_SECRET=… CORS_ALLOWED_ORIGINS=http://localhost:3000 FRONTEND_URL=http://localhost:3000 \
AI_INTERNAL_SECRET=… DEMO_SEED_ENABLED=FALSE \
java -jar backend/build/libs/elekeza-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
curl -s localhost:8080/actuator/health
```

**Acceptance evidence:** log lines `Successfully applied 21 migrations … now at version v21`, no Hibernate validation error, health `{"status":"UP"}`, and a repeat boot showing 0 migrations applied (idempotency).

---

### R-07 · Close the payment-verification bypass *(P1)*

**Why:** `MpesaStatusVerifier.verify` returns `Confirmed` whenever `FEES_MPESA_MODE != "live"`, and `docker-compose.yml` defaults `MPESA_ENVIRONMENT=production` with `FEES_MPESA_MODE=mock`. In that combination a forged callback for a known pending checkout finalises a payment (`ELEKEZA_SECURITY_AUDIT.md` §4).

**Change:**

1. In `MpesaStatusVerifier`, return `Unavailable` (park for reconciliation) instead of `Confirmed` when not live — never "confirm" without contacting the provider.
2. Add a startup assertion: `MPESA_ENVIRONMENT=production` + `FEES_MPESA_MODE!=live` → refuse to boot, mirroring `DemoSeedGuard`.
3. Change the compose default to `FEES_MPESA_MODE: ${FEES_MPESA_MODE:-disabled}` and make the callback return 503 in `disabled`.

**Acceptance evidence:** a test asserting `verify()` never returns `Confirmed` when `mode != live`; a boot test showing the production/mock combination is refused; existing 8 payment test classes still green.

---

### R-08 · Scope the service-worker cache to the signed-in user *(P1)*

**Why:** authenticated `/api/*` responses are cached in global, non-user-scoped caches that survive logout. On a shared school tablet, learner B can be served learner A's progress or preferences offline (`SEC-04`).

**Change:** in `frontend/next.config.ts` clear the API caches on logout and whenever `/auth/me` changes identity (e.g. a `caches.delete(...)` call in the auth provider's logout and in `sessionRefresh` failure path), and key cache names by user id where practical.

**Acceptance evidence:** a Playwright test — log in as learner A, load progress, log out, log in as B, go offline, request the same URL → response is B's or a network error, never A's data.

---

### R-09 · Monitor the thing *(P1 — decision + 2 hours)*

**Why:** no error reporting on backend or AI; `SENTRY_DSN_*` is advertised in `.env.example` but no SDK is present. A production failure is discovered by a teacher, not an operator.

**Change:** add the Sentry SDK to `backend/build.gradle.kts` and `ai-elewa/requirements.txt` (frontend already has the DSN wired), or explicitly accept "no monitoring" in the pilot agreement.

**Acceptance evidence:** a deliberate exception in a staging build appears in the Sentry project within 60 s.

---

## Phase 2 — Pilot hardening (week 2)

| ID | Item | Why | Acceptance |
|---|---|---|---|
| R-10 | Tag the release (`v0.2.0-pilot`) and write a CHANGELOG entry for the consolidation | No release tag exists on the deployable commit | `git tag -n` shows the tag on the deployed SHA |
| R-11 | Fix the forgot-password oracle (`SEC-03`) | 500 for registered vs 200 for unknown when SMTP fails | Invalid-SMTP test: both cases return the same body/status |
| R-12 | Rate-limit `/api/auth/forgot-password` and `/api/institutions/register` (`SEC-07`) | Both are unthrottled public writes | 6th request in 60 s → 429 |
| R-13 | Replace the `/api/auth/**` permitAll prefix with an explicit endpoint list (`SEC-06`) | Fail-open for any future auth controller | `SecurityConfig` lists each path; all auth tests green |
| R-14 | Set `Secure` on the `XSRF-TOKEN` cookie (`SEC-09`) | Missing flag; only masked by HTTPS | `Set-Cookie` inspection shows `Secure` |
| R-15 | Remove `svg`/image types from the content upload allowlist or serve them with `Content-Disposition: attachment` (`SEC-10`) | Latent stored XSS; they cannot be text-extracted anyway | Upload `.svg` → 415 |
| R-16 | Add `.env*` to the root `.gitignore` (`SEC-11`) | `.env.production` would be tracked today | `git check-ignore -v .env.production` → ignored |
| R-17 | Reconcile HSTS: nginx sends `includeSubDomains`, the app deliberately does not (`DEP-11`) | Contradictory policy on the same origin | Headers from one host agree |
| R-18 | Make `docker compose up` honest: either require the TLS overlay in the README, or ship a self-signed dev cert path (`DEP-05`) | Documented one-command start produces a restarting nginx | Fresh clone → `docker compose up` → stack healthy |
| R-19 | Drop the unused Redis `depends_on` (or consume Redis) (`DEP-09`) | Hard startup dependency on an unused service | Backend starts without Redis |
| R-20 | Fix the 5 lint warnings and commit them | Gate is green but noisy; 4 of 5 are in uncommitted code | `npm run lint` → 0 problems |
| R-21 | Correct the stale documentation set (see below) | Documentation currently asserts three false repository facts | Each corrected line cites the command that proves it |

**R-21 specifics** — these claims are demonstrably wrong as of this audit:

| Document | Claim | Reality |
|---|---|---|
| `RELEASE_CHECKLIST.md` | "Push pending owner approval" | Already pushed (`origin/consolidation` = `fa6e7aa`) |
| `CHANGELOG.md` | "`main` is the June 2026 MVP commit" | Local `main` = consolidated head |
| `ELEKEZA_README.md` §20 | "`git rev-list release/v0.1.0..staging` = 0" | Meaningless: `origin/staging` has no common ancestor |
| `ELEKEZA_README.md` §16 | Backend 269 tests; E2E 31 | Backend 417 (64 classes); E2E 52 |
| `ELEKEZA_README.md` §15 / `GuardianLinkLifecycleController` doc | "every check consults `currentlyActive`" | Three endpoints do not (R-01) |
| `docs/testing/TEST_RESULTS.md` | Frontend build and AI suite "BLOCKED — disk full" | Both complete on this machine; disk is 94% used, 16 GB free |

---

## Phase 3 — Before public launch (post-pilot evidence)

| ID | Item | Gate |
|---|---|---|
| R-22 | Run `pytest -m live_full` against a real provider and record model/latency/cost | No model integration may be called "operational" before this |
| R-23 | One real M-Pesa sandbox STK push → callback → allocation → receipt, on a staging host with a public HTTPS callback | Payments stay visible-but-deferred until this passes |
| R-24 | One real SMS and one real password-reset email delivered | Users otherwise cannot reset a password unassisted |
| R-25 | R2 upload path exercised (one PDF round-trip) | Uploads otherwise die with the container filesystem |
| R-26 | Backup + restore drill executed and timed (`scripts/db-restore-drill.sh`) | RTO/RPO become numbers, not intentions |
| R-27 | Five-role acceptance against the **hosted** URL, with two real accounts per role | Local green ≠ deployed green |
| R-28 | Rollback rehearsal (previous image tag) | DEP-04 |
| R-29 | Off-site backup destination + schedule | Pilot commitment in the README |
| R-30 | Android: signing config, fresh build from current tree, device smoke test | The current APK is a July WebView wrapper |

---

## Critical path

```
R-03 (commit)  ──►  R-01 (authz fix)  ──►  R-02 (container)  ──►  R-06 (PG16 gate)
                                                              └──►  R-05 (CI on branch)
                                                                          │
R-04 (owner: repoint main) ──────────────────────────────────────────────┤
                                                                          ▼
                                                          first preview deployment
                                                                          │
                                                       R-09 + R-27 (monitor + hosted acceptance)
                                                                          │
                                                                       launch
```

**Everything on the left of the first deploy is hours, not days.** The schedule risk is not engineering: it is credentials (R-22…R-25) and the owner decision in R-04.

---

## What should NOT be promised for the next launch date

- **Live M-Pesa money movement.** The code is careful, the verification is bypassed outside `live`, and no real transaction has ever run (R-07, R-23).
- **AI features presented as working.** Every executed AI test used a dummy key and a deterministic mock client. Model IDs are valid against Groq's live catalogue, but no completion has been produced (R-22).
- **SMS/email-dependent flows.** Password reset is a mock; a pilot user who forgets a password has no self-service path (R-24).
- **Play Store / Android distribution.** Unsigned WebView wrapper, stale APK (R-30).
- **"Monitored production."** There is no error reporting today (R-09).
- **"Tested on PostgreSQL."** True only after R-06 is executed and logged.
