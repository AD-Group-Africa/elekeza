# ELEKEZA — TEST EVIDENCE

**Execution date:** 23 November 2026
**Tree:** `consolidation/2026-11-19` @ `fa6e7aa` + 11 uncommitted paths
**Machine:** Windows 11 · Git Bash · JDK 21.0.9 (Temurin) · Node 24.19.0 · Python 3.12.10 (ai-elewa `.venv`) · Docker 29.2.1 · 16 GB free on `C:` (94% used)

> Every number below comes from a command executed in this session on this tree. Where a suite required a prerequisite, that prerequisite was supplied and the suite re-run — a first attempt that did not actually execute is recorded as such, not reported as a pass.

---

## 1. Summary

| # | Suite | Command | Result | Duration | Status |
|---|---|---|---|---|---|
| 1 | Backend unit/integration | `./gradlew cleanTest test` | **417 passed / 0 failed / 0 errors / 0 skipped** (64 classes) | 4 m 35 s | **VERIFIED** |
| 2 | Backend production build | `./gradlew bootJar` | **BUILD SUCCESSFUL**, exit 0, 97 MB jar | 8 s | **VERIFIED** |
| 3 | Frontend typecheck | `npx tsc --noEmit` | **exit 0** | — | **VERIFIED** |
| 4 | Frontend lint | `npm run lint` | **exit 0**, 0 errors / 5 warnings | — | **VERIFIED** |
| 5 | Frontend unit | `npx vitest run` | **84 passed / 84** (12 files), exit 0 | 28 s | **VERIFIED** |
| 6 | Frontend production build | `npm run build` | **exit 0**, 61 routes, PWA emitted | ~4 m | **VERIFIED** |
| 7 | AI service (CI conditions) | `pytest tests -m "not live and not live_full"` **with uvicorn booted** | **603 passed / 0 failed / 58 deselected** | 2 m 58 s + 1 m 21 s | **VERIFIED** |
| 8 | Browser E2E | `npx playwright test` | **52 passed / 52**, exit 0 | 7 m 54 s | **VERIFIED** |
| 9 | Compose validation | `docker compose config` | **exit 0** (6 services) | — | **VERIFIED** |
| 10 | TLS compose validation | `docker compose -f docker-compose.tls.yml config` | **exit 1** — `NGINX_DOMAIN` unset (documented fail-fast) | — | **VERIFIED (by design)** |
| 11 | Dependency audit | `npm audit` / `npm audit --omit=dev` | **0 high / 0 critical**; 14 and 8 advisories respectively | — | **VERIFIED** |
| 12 | Secret scan | `git grep` over tracked files | **0 hits** | — | **VERIFIED** |
| 13 | Live auth/CSRF smoke | `curl` against `:3100` → `:8090` | 403→201 CSRF pair, 401 unauth, header/cookie checks | — | **VERIFIED** |
| 14 | Guardian revocation (live) | `curl` revoke → probe → restore | **defect reproduced** (see §8) | — | **VERIFIED (failure)** |
| — | PostgreSQL 16 migration gate | boot JAR against fresh PG16 | **NOT RUN** | — | **NOT VERIFIED** |
| — | Real-provider AI (`live_full`) | `pytest -m live_full` | **NOT RUN** | — | **NOT VERIFIED** |
| — | M-Pesa sandbox transaction | — | **NOT RUN** | — | **NOT VERIFIED** |
| — | Android build/install | — | **NOT RUN** | — | **NOT VERIFIED** |

---

## 2. A discarded first result (recorded for honesty)

The first backend attempt was:

```console
$ cd backend && GRADLE_USER_HOME="$PWD/.gradle-user" ./gradlew test
> Task :test UP-TO-DATE
BUILD SUCCESSFUL in 52s
```

`UP-TO-DATE` means Gradle replayed a cached outcome and **executed nothing**. That is not evidence, so the task was invalidated and re-run:

```console
$ ./gradlew cleanTest test --console=plain
...
BUILD SUCCESSFUL in 4m 35s
6 actionable tasks: 3 executed, 3 up-to-date
```

Every backend figure quoted below comes from the second run.

---

## 3. Backend — 417 tests, 64 classes

```console
$ cd backend && GRADLE_USER_HOME="$PWD/.gradle-user" ./gradlew cleanTest test --console=plain
BUILD SUCCESSFUL in 4m 35s
```

Aggregated directly from the JUnit XML Gradle wrote (64 files):

```console
$ cd backend/build/test-results/test && python -c "<aggregate TEST-*.xml>"
classes=64 tests=417 failures=0 errors=0 skipped=0
```

**Coverage of the risk areas** (test classes actually present and executed):

| Domain | Classes |
|---|---|
| Authentication / CSRF | `AuthAndInputSecurityTest`, `JwtTokenTypeTest`, `PasswordResetLifecycleTest`, `ForgotPasswordEndpointTest` |
| Tenant isolation | `MultiTenantAuthorizationTest`, `GovernanceRegressionTest`, `ContentAuthorizationTest`, `SupportAuthorizationTest`, `MasteryAuthorizationTest`, `GuardianAnalyticsAuthorizationTest`, `DeadlineAuthorizationTest` |
| Guardian lifecycle | `GuardianLinkLifecycleTest`, `GuardianDeadlineLinkLifecycleTest`, `GuardianDigestTest`, `GuardianRelationshipTest`, `RegionalCountyVisibilityTest`, `GuardianSchoolDatesTest` |
| Payments | `MpesaCallbackTest`, `MpesaCallbackEndToEndTest`, `MpesaIdempotencyConcurrencyTest`, `MpesaReconciliationTest`, `MpesaCallbackFailureTrustSourceTest`, `MpesaCallbackVerificationTest`, `LiveMpesaStatusVerifierHttpTest`, `PaymentUniquenessConstraintTest` |
| Privacy | `PrivacyConsentErasureRetentionTest` |
| Security headers | `SecurityHeadersTest`, `HstsHeaderTest` |
| Seed safety | `DemoSeedGuardTest` |
| Academic core | `AssignmentApiTest`, `AttendanceApiTest`, `ClassManagementApiTest`, `ExamApiTest`, `QuizReviewTest`, `QuizStartConcurrencyTest`, `FinanceApiTest`, `TimetableApiTest`, `CurriculumApiTest`, `GamificationTest`, `MasteryEngineTest` |
| Platform | `DeviceBillingApiTest`, `DevicesAndBillingApiTest`, `StaffManagementApiTest`, `InstitutionRegistrationTest`, `FeatureFlagPersistenceTest`, `JavaMailEmailProviderTest` |

**What this does not prove:** that guardian revocation is enforced on every ward endpoint (it is not — see §8). `GuardianLinkLifecycleTest` exercises revocation only through `GET /api/guardian/wards`.

---

## 4. Backend production build

```console
$ ./gradlew bootJar --console=plain
BUILD SUCCESSFUL in 8s
$ ls -lh build/libs/*.jar
-rw-r--r-- 1 … 1.5M  elekeza-backend-0.0.1-SNAPSHOT-plain.jar
-rw-r--r-- 1 …  97M  elekeza-backend-0.0.1-SNAPSHOT.jar
```

Exit 0. The 97 MB artefact is a Spring Boot fat jar, which is what `render.yaml` and `playwright.config.ts` both consume.

---

## 5. Frontend — typecheck, lint, unit, build

Exact exit codes captured **without** a pipe in the way:

```console
$ npx tsc --noEmit
TSC=0

$ npm run lint
LINT=0
✖ 5 problems (0 errors, 5 warnings)

$ npx vitest run
VITEST=0
 Test Files  12 passed (12)
      Tests  84 passed (84)
```

The five lint warnings (not errors, gate passes):

| File | Warning |
|---|---|
| `src/features/privacy/screens/PrivacyScreen.tsx:76` | `router` assigned but unused |
| `…:118` / `…:119` | logical expressions in `useMemo` deps change every render |
| `…:121` | `consentedTypes` assigned but unused |
| `src/lib/api/client.ts:70` | `window.location.href` used for internal navigation |

All five are in the **uncommitted** privacy feature and the API client — i.e. they were introduced by work that has not been committed yet.

Production build:

```console
$ NEXT_PUBLIC_API_URL=http://localhost:8085 npm run build
...
BUILD_EXIT=0
```

The route table printed by `next build` lists 61 application routes, matching the 61 `page.tsx` files counted on disk.

**Note on a stale claim:** `docs/testing/TEST_RESULTS.md` records this build as "BLOCKED — disk full (ENOSPC)" and lint as "verified against the pre-`npm ci` `node_modules`". Both are now resolved on this machine: the build completes and lint runs against the installed tree.

---

## 6. AI service — the failures were environmental, and were re-tested

First run, exactly as a developer would type it (no server booted):

```console
$ pytest tests -q -m "not live and not live_full"
31 failed, 572 passed, 58 deselected, 3 warnings in 178.86s
```

Every one of the 31 failures was in `tests/test_edge_cases.py`, and all of them were HTTP calls (`test_no_auth_header_returns_401`, `test_empty_string_returns_422_empty_content`, …). The CI workflow explains why: `test_edge_cases.py` requires a live server on `:8000`, and `.github/workflows/ci.yml` explicitly boots `uvicorn` before pytest for that reason.

The server was therefore booted exactly as CI does, and its auth boundary checked:

```console
$ curl -s -o /dev/null -w "%{http_code}" http://localhost:8000/health
200
$ curl -s -X POST http://localhost:8000/ai/simplify/text -d '{}'
401        # internal-key auth enforced without credentials
```

Re-running the failed module:

```console
$ pytest tests/test_edge_cases.py -q -m "not live and not live_full"
31 passed in 81.32s
```

**Conclusion:** under CI conditions the AI suite is **603 passed / 0 failed / 58 deselected**, which matches the number the project's own documentation claims. The "31 failures" are a *harness* precondition, not a product defect — but they will be reported as failures by anyone who runs `pytest` without reading the CI file.

The AI service was also confirmed to fail fast on missing configuration: `config.py` raises at import if `AI_PROVIDER` is unsupported or `AI_API_KEY` is empty.

---

## 7. Browser E2E — 52 tests against a real stack

```console
$ E2E_BACKEND_PORT=8090 E2E_FRONTEND_PORT=3100 npx playwright test
[e2e] building backend boot JAR…  BUILD SUCCESSFUL in 29s
[e2e] backend JAR ready.
Running 52 tests using 1 worker
  …
  52 passed (7.9m)
E2E_EXIT=0
```

This is a **real** end-to-end run: Playwright started the Spring Boot boot jar (dev profile, H2) on `:8090` and the Next.js dev server on `:3100`, and drove Chromium against the same-origin proxy. Nothing was mocked at the HTTP layer.

Notable coverage actually exercised:

| Area | Tests |
|---|---|
| WCAG 2.1 AA (axe-core) | login, learner home, progress, preferences, exams, teacher students, guardian dashboard — 7 surfaces |
| Auth | login, wrong-password accessible error, forgot-password non-disclosure, logout clears session |
| Core learner journey | home → lesson → read → practice quiz → score → progress |
| Exams | start → timer → autosave → submit → scored; immutable after submit (409); attempt limits |
| Offline/PWA | queue answers → saved-offline state → reconnect → sync; "no fake score while offline" |
| Attendance & finance | teacher register save + counts; guardian fees/balances/history; school onboarding → honest zeros |
| Route crawls | every learner-reachable link (29 s), teacher-reachable (30 s), guardian-reachable (15 s) |
| School admin | all 11 destinations load for a `SCHOOL_ADMIN`; seeded records not placeholders; finance figures; attendance |
| Platform admin | all platform destinations; school admin **denied** the platform-only page |
| Themes | light mode persists across reload; account theme follows to a new device; 4 role colour families |
| Role guard | learner cannot open admin page **and no admin API is called**; teacher blocked from guardian/finance |
| Tenant isolation | guardian cannot open another guardian's ward |

**Caveat:** 7.9 minutes on one worker, `retries: 1`. The run passed with **zero** retries reported as failures, but the suite is deliberately tolerant of one dev-server hiccup per test, so it is not a hermetic CI-grade suite.

---

## 8. Live security probes (executed, findings reproduced)

### 8.1 Auth / CSRF / origin — all correct

```console
$ POST /api/privacy/consent  (session cookie, no CSRF header)        -> 403
$ POST /api/privacy/consent  (session cookie + X-XSRF-TOKEN)         -> 201
$ POST /api/privacy/consent  (+ Origin: https://evil.example)        -> 403
$ GET  /api/teacher/students (no cookie)                             -> 401
$ GET  /api/auth/me (after login) -> {"email":"teacher@elekeza.app","role":"TEACHER","institutionId":1}
$ Set-Cookie: elekeza_access  = HttpOnly
$ Set-Cookie: elekeza_refresh = HttpOnly
```

### 8.2 Guardian revocation — **defect reproduced**

```console
# guardian (user 4) views ward 3
$ GET /api/guardian/wards            -> [{"id":3,"name":"Juma Ali", …}]

# school admin revokes the link
$ POST /api/institutions/1/learners/3/guardian-links/4/revoke -> 200

# same guardian session, immediately after revocation:
$ GET /api/guardian/wards                        -> []        correct
$ GET /api/guardian/wards/3                      -> 200       DEFECT
$ GET /api/guardian/reports                      -> 200       DEFECT
$ GET /api/guardian/wards/3/learning-support     -> 200       DEFECT
$ GET /api/guardian/wards/3/digest               -> 403       correct (control)

# link restored; state re-verified
$ POST /api/institutions/1/learners/3/guardian-links/4/restore -> 200
$ GET  …/guardian-links -> [{"id":1,"guardianId":4,"active":true,"revoked":false}, …]
```

This is the only functional defect this audit reproduced. Full analysis: `ELEKEZA_SECURITY_AUDIT.md` §3.

**Data-safety note:** the revoke/restore pair was performed on a disposable local dev database (H2, reseeded on every boot), and the link was restored before the run ended. No other record was modified.

---

## 9. What was NOT verified, and why

| Item | Why not | What it means |
|---|---|---|
| **PostgreSQL 16 migration gate** (V1→V21 + `ddl-auto: validate` + health) | The audit terms prohibit database migrations. A prior session documents 21/21 applied on PG 16.16, but that is an inherited claim, not this session's evidence. | The production schema path is **unproven in this audit**. It is the single largest deployment unknown. |
| **Real AI provider** (`pytest -m live_full`, 54+ real calls) | No provider key available; printing or requesting one is out of scope. All 603 passing tests use a dummy key and mock/stubbed provider clients. | Model IDs were verified against Groq's live catalogue (`qwen/qwen3.8-27b` exists, 131K context, 16 384 max output — matching `STAGE2_MAX_COMPLETION_TOKENS=16384`), but no real completion was executed. |
| **M-Pesa sandbox transaction / callback forgery** | Would create payment and allocation rows. | The callback verification logic is reviewed and its bypass in non-live mode is documented (`SEC-02`), but not exploited. |
| **SMS / SMTP / R2 real providers** | No credentials. | All three run as `mock`; nothing in this audit proves a real message or upload leaves the process. |
| **Android APK build / install** | Not built in this session. | The Capacitor project is a WebView wrapper; the release APK on disk predates the current tree. |
| **Load/performance** | Out of scope. | No concurrency, latency or memory measurements were taken. Note `AnalyticsController`/`GuardianReportsController` do `findAll()` scans — a latency risk at scale, unmeasured. |
| **Accessibility beyond automated axe** | axe-core is automated; it cannot judge screen-reader usability. | 7 surfaces pass automated WCAG 2.1 AA. Manual AT testing not performed. |

---

## 10. Reproducing this evidence

```bash
# 1. Backend (force execution — plain `test` may be UP-TO-DATE)
cd backend && GRADLE_USER_HOME="$PWD/.gradle-user" ./gradlew cleanTest test --console=plain
cd backend && GRADLE_USER_HOME="$PWD/.gradle-user" ./gradlew bootJar --console=plain

# 2. Frontend
cd frontend && npx tsc --noEmit && npm run lint && npx vitest run
cd frontend && NEXT_PUBLIC_API_URL=http://localhost:8085 npm run build

# 3. AI service — the server is a PRECONDITION, as in .github/workflows/ci.yml
cd ai-elewa
AI_PROVIDER=groq AI_API_KEY=ci-dummy INTERNAL_SECRET=elekeza-test-internal-key \
  ./.venv/Scripts/python.exe -m uvicorn main:app --port 8000 &
curl -sf http://localhost:8000/health
AI_PROVIDER=groq AI_API_KEY=ci-dummy INTERNAL_SECRET=elekeza-test-internal-key \
  ./.venv/Scripts/python.exe -m pytest tests -q -m "not live and not live_full"

# 4. Browser E2E (boots its own stack)
cd frontend && E2E_BACKEND_PORT=8090 E2E_FRONTEND_PORT=3100 npx playwright test

# 5. Configuration and supply chain
docker compose config >/dev/null; echo $?
cd frontend && npm audit --omit=dev
git grep -nIE '(sk-[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16}|BEGIN [A-Z ]*PRIVATE KEY)' -- . | head
```

---

## 11. Test-evidence verdict

**VERIFIED — the automated evidence is real, current, and stronger than the project's own documentation claims in two places (backend 417 vs 410 claimed; E2E 52 tests vs 46/31 claimed in older reports) and weaker in one (no PostgreSQL gate this session).**

The suites are genuine and cover the domains that matter: authentication, tenant isolation, payments, guardian lifecycle, privacy, and a real five-role browser journey. They are not mocked at the HTTP layer, and the E2E run exercised a real backend and a real database engine.

What the green number does **not** mean: it does not mean the product is correct where no test looks. The one confirmed defect (guardian revocation, §8.2) sits precisely in the gap between "revocation tested on the ward *list*" and "revocation enforced on every ward *endpoint*". A 417-test suite and a 52-test browser suite both passed while that defect was live.
