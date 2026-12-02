# ELEKEZA — EXECUTIVE AUDIT

**Date:** 23 November 2026
**Subject:** Elekeza inclusive learning platform — autonomous forensic audit
**Tree:** `consolidation/2026-11-19` @ `fa6e7aa` (2026-11-20) + 11 uncommitted paths
**Mode:** read-only inspection, executed verification, generated reports
**Full evidence:** `ELEKEZA_TEST_EVIDENCE.md` · `ELEKEZA_SECURITY_AUDIT.md` · `ELEKEZA_GIT_LINEAGE_AUDIT.md` · `ELEKEZA_FEATURE_COMPLETION_MATRIX.md` · `ELEKEZA_DEPLOYMENT_READINESS.md` · `ELEKEZA_REMEDIATION_ROADMAP.md`

---

## 1. Verdict

> ## **NOT READY FOR PRODUCTION LAUNCH.**
> ## **CONDITIONALLY READY FOR A HOSTED PILOT — after four fixes totalling roughly one working day.**

The engine is real. The delivery is not finished.

Every automated suite was executed on this tree and **every one is green**: 417 backend tests, 84 frontend unit tests, 603 AI-service tests, 52 browser end-to-end tests against a live backend, plus both production builds. That is not a paper claim — the commands, exit codes and result files are in `ELEKEZA_TEST_EVIDENCE.md`.

And yet the platform is not launch-ready, for three reasons that a green test suite cannot fix:

1. **A revoked guardian can still read the child's record.** Reproduced live: after revocation the ward *list* correctly empties, while the ward *detail*, *reports* and *learning-support* endpoints all return **200** with real scores. Three files, three lines.
2. **The deployable artefacts have never been deployed, and one of them is broken.** The frontend container ignores the API URL it is given and bakes `localhost` into its proxy target — it could not reach its own backend.
3. **Nothing external is proven.** AI, M-Pesa, SMS, email and object storage are *all* stubs in every executed test. The product works, end-to-end, with itself.

---

## 2. Readiness scorecard

| Dimension | Weight | Score | One-line basis |
|---|---|---|---|
| Core product functionality | 25% | **88** | Five roles, 61 pages, 190 endpoints, full learner journey + exam engine verified in a real browser |
| Automated test evidence | 15% | **92** | 1 156 passing checks executed today (417 + 84 + 603 + 52); the only gap is no PostgreSQL gate |
| Security & authorization | 20% | **58** | Strong foundations (CSRF, RBAC, payment verification, no secrets) undermined by one reproducible authz gap |
| Database confidence | 10% | **40** | 21 migrations present and exercised on H2; PostgreSQL 16 unproven in this audit |
| Integrations | 10% | **10** | Every third party is mocked; no credential has ever been exercised |
| Deployment readiness | 10% | **56** | Configs exist and validate; container defect; CI not on the release branch; nothing deployed |
| Observability & operability | 5% | **20** | No error reporting, no uptime checks, restore drill not executed |
| Repository governance | 5% | **45** | Coherent mainline, but three disconnected histories and an orphan default branch |

### **Overall: 61% — "working product, unfinished delivery."**

*(Weights × scores above: 22.0 + 13.8 + 11.6 + 4.0 + 1.0 + 5.6 + 1.0 + 2.25 = 61.25.)*

Splitting the same data by audience:

- **Engineering quality of the application: ≈ 85%.** This is a well-built Spring Boot + Next.js product with genuine security engineering and unusually good test coverage.
- **Readiness to operate it for a real school: ≈ 45%.** Credentials, deployment, monitoring and one authorization fix stand between the code and a pilot.

---

## 3. What is genuinely strong (verified, not charitable)

| Strength | Proof |
|---|---|
| **The product actually works.** Learner registers, onboards, reads a lesson, takes a server-scored quiz, sits a timed exam with autosave and immutable submission, goes offline and syncs back, and sees honest progress. | `journey.spec.ts`, `exam.spec.ts`, `offline.spec.ts` — 52/52 browser tests green |
| **Security engineering is deliberate.** Non-XOR CSRF handler matched to the axios client, HttpOnly cookies, `type=access` JWT claim validation, hashed single-use reset tokens, suspension cutting the refresh leg, explicit CORS allowlist with a wildcard assertion, conservative HSTS. | Live probes: 403 → 201 CSRF pair, foreign-origin 403, unauth 401 |
| **Payment callback is defensively written.** Unknown-id rejection, amount binding, terminal-state immutability, independent provider verification, audit log on every branch. | `MpesaService.processCallback`, 8 payment test classes |
| **Tenant isolation is tested, not asserted.** Cross-tenant 404 matrices across learners, attendance, assignments, fees, receipts, guardian wards. | `MultiTenantAuthorizationTest`, `GovernanceRegressionTest` |
| **No secrets in the repository.** Zero hits for key patterns across all tracked files; only `.env.example` files are tracked. | `git grep` secret patterns → 0 |
| **Zero high/critical dependency advisories.** The one reported high (`follow-redirects`) is confirmed closed. | `npm audit` → 0 high, 0 critical |
| **The demo-admin hazard is closed properly.** `DemoSeedGuard` refuses to boot with committed demo credentials outside dev/test. | `DemoSeedGuardTest` + config review |
| **Documentation culture.** A large, dated, evidence-tagged document set — over-optimistic in places, but far better than silence. | `docs/` (35 top-level docs + 12 subfolders) |

---

## 4. The findings that matter

Ranked by what they would cost in the real world, not by how interesting they are.

| # | Finding | Severity | Evidence |
|---|---|---|---|
| 1 | **Revoked/expired guardian links still grant ward detail, reports and support profiles** | **High** | Reproduced live (`SECURITY_AUDIT` §3) |
| 2 | **Frontend container bakes `localhost` as its API proxy target** — cannot reach the backend | **High** | Manifest inspection + `grep -c ARG` → 0 (`DEPLOYMENT` §5) |
| 3 | **Three disconnected Git histories; GitHub's default branch is a 2-commit orphan** | **High** | `merge-base` returns nothing for all three pairs (`LINEAGE` §1) |
| 4 | **CI never runs on the branch that holds the product** | **High** | `ci.yml` triggers `main`/`release/**` only |
| 5 | **Production database path unproven** — 21 migrations never run on PostgreSQL here | High | Not executed (prohibited); inherited claim only |
| 6 | **Payment verification bypassed whenever `FEES_MPESA_MODE != live`**, while compose defaults `MPESA_ENVIRONMENT=production` | Medium | `MpesaStatusVerifier`, `docker-compose.yml` |
| 7 | **Service-worker caches are not user-scoped** — shared-device data exposure after logout | Medium | `next.config.ts` runtime caching |
| 8 | **No error reporting on backend or AI**, despite advertised `SENTRY_DSN_*` | Medium | `build.gradle.kts`, `requirements.txt` |
| 9 | **Forgot-password leaks account existence when SMTP fails** (500 vs 200) | Medium | `AuthService.forgotPassword` |
| 10 | **~11 files of finished work uncommitted and unpushed** on a 94%-full disk | Medium | `git status --porcelain` |

---

## 5. Evidence quality statement

This audit was asked to distinguish what is verified from what is merely claimed. Here is that distinction, explicitly.

**VERIFIED by execution in this session**

- Backend suite: `cleanTest test` → **417 passed / 0 failed / 0 skipped**, 64 classes, 4 m 35 s
- Backend build: `bootJar` → exit 0, 97 MB artefact
- Frontend: `tsc --noEmit` exit 0; `eslint` exit 0 (0 errors, 5 warnings); `vitest run` **84/84** (12 files)
- Frontend build: `next build` → exit 0, 61 routes, PWA emitted
- AI service: `pytest` **603 passed / 0 failed / 58 deselected** — *after* booting uvicorn as CI does. The first run (572/31) was discarded as an environment artefact and the failed module re-run to 31/31.
- Browser E2E: `playwright test` → **52/52 passed, 7 m 54 s**, real Spring Boot + H2 + Next.js stack
- Configuration: `docker compose config` exit 0; TLS overlay exit 1 on a missing, documented variable
- Supply chain: `npm audit` 0 high / 0 critical; secret scan 0 hits
- Live security probes: CSRF 403→201, foreign origin 403, unauth 401, HttpOnly cookies, **guardian revocation defect reproduced**

**PARTIALLY VERIFIED (code or config reviewed, not exercised)**

- Payment callback bypass in non-live mode (not exploited — would mutate payment rows)
- Forgot-password enumeration oracle (no real SMTP configured)
- Netlify deployment shape (`publish = ".next"` with the Next runtime plugin)
- Render port binding (`PORT` is inert in the JVM; works only because both default to 8080)
- Android/Capacitor packaging

**NOT VERIFIED (not executed, and stated as such)**

- PostgreSQL 16 migration gate — **prohibited by the audit terms** (no migrations)
- Real AI provider (`-m live_full`, 54+ real calls) — no key available
- Any real M-Pesa, SMS, SMTP or R2 interaction — no credentials
- Load, latency, memory and concurrency behaviour
- Manual assistive-technology testing (automated axe is not a screen reader)
- Anything deployed anywhere — nothing has ever been deployed

**FAILED (executed and wrong)**

- Guardian revocation enforcement on `GET /api/guardian/wards/{id}`, `GET /api/guardian/reports`, `GET /api/guardian/wards/{id}/learning-support`
- Frontend container build path (API base not passed through)
- First AI test run without the CI server precondition (documented, then corrected)

**A note on the discipline required here:** the backend `test` task initially reported `BUILD SUCCESSFUL` while actually being `UP-TO-DATE` — i.e. it executed nothing. That result was discarded and the suite forced to re-run. Similarly, the AI suite's first result (31 failures) was not reported as a product failure, because reading `.github/workflows/ci.yml` showed the tests require a booted server; the module was re-run to 31/31. Neither correction changed the verdict; both would have changed the evidence.

---

## 6. What the documentation claims vs. what is true

The repository's own reports are detailed and mostly honest, but several load-bearing claims are now false. Anyone reading them instead of the code would be misled:

| Claim | Reality |
|---|---|
| "417 tests" / "410 tests" / "269 tests" across different docs | 417 today (64 classes) |
| "E2E 31/31" (README) / "46-test browser E2E" (commit) | **52 tests**, all passing |
| "Push pending owner approval" | Already pushed |
| "`main` is the June MVP commit" | Local `main` = consolidated head |
| "Frontend build BLOCKED — disk full" | Builds cleanly; 16 GB free |
| "Every check consults `currentlyActive`" | Three endpoints do not |
| "GitHub default is `staging`, 2 commits not on the main line" | It is an **orphan** — no common ancestor at all |

The pattern is consistent: **the documentation overstates completeness and understates structural risk.** That is worth naming, because the next reader of these documents is likely making a launch decision.

---

## 7. Launch decision

### Production launch: **NO-GO**

Six independent blockers, any one of which is sufficient:

1. A revoked guardian retains access to a minor's education record (SEC-01).
2. The frontend container cannot reach the backend as configured (DEP-01).
3. Production PostgreSQL has not been exercised (DEP-03).
4. CI does not cover the release branch (DEP-02).
5. No deployment, no rollback rehearsal, no monitoring (DEP-04/06).
6. No third-party integration has ever contacted its provider (integrations).

### Hosted pilot: **GO — conditional on four items**

| # | Condition | Effort | Owner |
|---|---|---|---|
| 1 | R-01: enforce `currentlyActive()` on the three guardian endpoints + regression tests | 2 h | Engineer |
| 2 | R-02: pass `NEXT_PUBLIC_API_URL` into the frontend image; exclude `.env*` | 1 h | Engineer |
| 3 | R-06: run and log the PostgreSQL 16 migration gate | 2 h | Engineer |
| 4 | R-03 + R-04: commit/push the working tree; owner repoints `main` | 1 h + decision | Owner |

**Additionally required, and non-negotiable for a pilot with real children's data:**

- Written disclosure to the school of exactly what is mocked: no live payments, no SMS, no password-reset email, AI responses are deterministic templates.
- The guardian-revocation fix must be deployed **before** any guardian link is revoked in production. Until then, revocation is cosmetic on three endpoints.

After those, the pilot is genuinely defensible: the product works, the tests are real, and the remaining gaps are credential-gated rather than code-gated.

---

## 8. The one-sentence summary

**Elekeza is a real, working, well-tested product sitting behind an unfinished delivery system and one serious authorization gap — roughly a day of engineering and one owner decision away from a defensible hosted pilot, and weeks of credential and operational work away from a production launch.**
