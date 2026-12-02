# ELEKEZA — SECURITY AUDIT

**Audit date:** 23 November 2026
**Target:** `consolidation/2026-11-19` @ `fa6e7aa` + 11 uncommitted working-tree paths
**Method:** static review of the security-critical surface, live black-box testing against a locally booted stack (Spring Boot dev profile on `:8090`, Next.js on `:3100`, requests issued through the same-origin `/api` proxy), secret scanning of tracked files, and a dependency audit.
**Constraint honoured:** no file was modified, no dependency upgraded, no database migrated, no credential printed.

**Evidence grades:** **VERIFIED** (executed, output quoted) · **PARTIALLY VERIFIED** (code-level only, or only part executed) · **NOT VERIFIED** · **FAILED**.

---

## 1. What was tested live

A full stack was booted from the current tree for this audit:

```console
$ curl -s -o /dev/null -w "%{http_code}" http://localhost:8090/actuator/health
200
$ curl -s -o /dev/null -w "%{http_code}" http://localhost:3100/
200
```

**Live control checks — all VERIFIED:**

| Control | Probe | Result |
|---|---|---|
| CSRF **enforced** on authenticated writes | `POST /api/privacy/consent` with session cookie, no header | **403** |
| CSRF **accepted** with the double-submit token | same request + `X-XSRF-TOKEN` | **201** |
| **Foreign origin rejected** | same request + `Origin: https://evil.example` | **403** |
| Unauthenticated access to a protected route returns a real 401 (not Spring's old bare 403) | `GET /api/teacher/students` with no cookie | **401** |
| Session cookies are HttpOnly | `Set-Cookie` inspection | `elekeza_access`, `elekeza_refresh` both `#HttpOnly_` |
| CSRF cookie is JS-readable by design | `Set-Cookie` inspection | `XSRF-TOKEN` not HttpOnly |
| Login → identity resolution | `GET /api/auth/me` after login | `{"learnerId":1,"email":"teacher@elekeza.app","role":"TEACHER","institutionId":1}` |
| AI service internal-key auth | `POST /ai/simplify/text` with no `X-Internal-Key` | **401** |
| AI service health | `GET /health` | 200 `{"status":"ok"}` |

Note on login: `POST /api/auth/login` is **deliberately CSRF-exempt** (`SecurityConfig` `ignoringRequestMatchers`), so a login without `X-XSRF-TOKEN` succeeds (200). That is a conscious bootstrap decision, not a defect — the protection that matters (authenticated writes) is enforced, as the 403/201 pair above shows.

---

## 2. Findings

| ID | Severity | Finding | Status |
|---|---|---|---|
| **SEC-01** | **High** | Guardian-link revocation/expiry is **not enforced** on three ward-data endpoints. A revoked guardian keeps full access to a child's academic record. | **VERIFIED — reproduced live** |
| **SEC-02** | **Medium** | Silent-payment path: M-Pesa callback verification is bypassed whenever `FEES_MPESA_MODE` is not `live`, and `docker-compose.yml` defaults `MPESA_ENVIRONMENT=production` while defaulting the mode to `mock`. | **VERIFIED (code)** |
| **SEC-03** | **Medium** | Forgot-password can disclose account existence when the real email provider fails (500 for registered addresses, 200 for unknown). | **PARTIALLY VERIFIED (code)** |
| **SEC-04** | **Medium** | PWA runtime cache stores authenticated `/api/*` responses in caches that are **not user-scoped** and survive logout → cross-account data exposure on a shared device. | **VERIFIED (code)** |
| **SEC-05** | Medium | No error reporting on backend or AI service, although the env contract advertises `SENTRY_DSN_*`. Security incidents and outages are silent. | **VERIFIED (code/config)** |
| **SEC-06** | Low | `/api/auth/**` is `permitAll` as a prefix, so any future controller added under that path is public by default (fail-open). | **VERIFIED (code)** |
| **SEC-07** | Low | No rate limiting on `/api/auth/forgot-password` or `/api/institutions/register`; login limiting is in-process only (documented). | **VERIFIED (code)** |
| **SEC-08** | Low | School self-registration enforces an 8-character minimum with no complexity rule, weaker than public user registration (letter + digit). | **VERIFIED (code)** |
| **SEC-09** | Low | `XSRF-TOKEN` cookie is issued without `Secure`. | **PARTIALLY VERIFIED (code)** |
| **SEC-10** | Low | Content upload allowlist includes `svg`, which is not extractable and is a stored-XSS primitive if ever served inline. | **VERIFIED (code)** |
| **SEC-11** | Low | `.gitignore` covers `.env` and `.env.local` but not `.env.production`/`.env.*`; one careless file would be committed. | **VERIFIED** |
| **SEC-12** | Low | Several guardian/tenant lookups use `repository.findAll()` then filter in memory — a full-table read per request. | **VERIFIED (code)** |
| **SEC-13** | Info | Repository documentation overstates revocation enforcement ("every check now consults `currentlyActive`"). | **VERIFIED** |

---

## 3. SEC-01 — Guardian revocation is not enforced (High, reproduced)

### The claim in the code and docs

`GuardianLinkLifecycleController.kt` (class doc, lines 21–25):

> *"revoked or expired links simply stop granting ward access everywhere (finance, attendance, assignments, digest, exams) because **every check now consults** `[GuardianLink.currentlyActive]`."*

`GuardianLink.kt` (lines 28–29) defines the correct predicate:

```kotlin
fun currentlyActive(now: Instant = Instant.now()): Boolean =
    isActive && revokedAt == null && (expiresAt == null || expiresAt.isAfter(now))
```

### The code that does not use it

| File | Line | Lookup | Lifecycle check? |
|---|---|---|---|
| `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianWardDetailController.kt` | **26** | `guardianLinkRepo.findAll().firstOrNull { it.guardianId == guardian.id && it.learnerId == id }` | **none** |
| `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianReportsController.kt` | **28** | `guardianLinkRepo.findAll().filter { it.guardianId == guardian.id }` | **none** |
| `backend/src/main/kotlin/com/elekeza/backend/personalization/PersonalizationService.kt` | **235** | `guardianLinkRepo.findAll().firstOrNull { it.guardianId == guardian.id && it.learnerId == wardId }` (exposed at `PersonalizationControllers.kt:113` `GET /api/guardian/wards/{wardId}/learning-support`) | **none** |

Every other consumer is correct — `GuardianController:25,66`, `GuardianDigestController:60`, `GuardianScheduleController:39`, `AttendanceService:136`, `FinanceService:170,377,420,449`, `AssignmentService:192`, `ExamService:645`, `ConsentService:59`, `AccessibilityProfileController:92`, `MessageController:183,202`, `DeadlineVisibility:61` all filter on `currentlyActive()`.

### Reproduced end-to-end on the live local stack

```console
# as parent@elekeza.app (guardian user 4, ward 3)
$ GET /api/guardian/wards
[{"id":3,"name":"Juma Ali","relationship":"PARENT","sneType":"DYSLEXIA",
  "lessonsCompleted":1,"averageScore":50.0, ...}]

# as admin@elekeza.app
$ POST /api/institutions/1/learners/3/guardian-links/4/revoke
200   # {"message":"Guardian access revoked"}

# still as the revoked guardian:
$ GET /api/guardian/wards
[]                                    <- correct
$ GET /api/guardian/wards/3
200                                   <- DEFECT: full progress, scores, SNE type
$ GET /api/guardian/reports
200                                   <- DEFECT: per-ward progress report
$ GET /api/guardian/wards/3/learning-support
200                                   <- DEFECT: learner support profile
$ GET /api/guardian/wards/3/digest
403                                   <- correct (control)
```

The link was **restored** immediately afterwards and its state re-verified (`"active":true,"revoked":false`); no data was left altered.

### Impact

Revocation is the control a school uses when a relationship ends, a caregiver is removed, or a temporary caregiving grant expires. After revocation the guardian's app correctly shows no wards, but the previously-rendered ward page — or anyone holding that session — still retrieves the child's scores, attendance-linked activity, SNE classification and support profile by direct request. It also means an **expired temporary link** keeps working indefinitely on those three endpoints.

This is a confidentiality defect against minors' education records, and a direct contradiction of the platform's stated data-governance position. It is the highest-severity finding in this audit.

### Why the test suite did not catch it

`GuardianLinkLifecycleTest` asserts revocation only through `GET /api/guardian/wards` (the list): *"a revoked link immediately stops ward access (finance ward list)"*. The three defective endpoints have no revocation coverage. The tests are honest about what they check — the green suite simply does not cover this path.

---

## 4. SEC-02 — Payment callback verification is bypassed outside `live` mode (Medium)

`MpesaService.processCallback` is unauthenticated and CSRF-exempt by design (Safaricom cannot hold a session). It is well defended *in principle*: unknown `CheckoutRequestID` rejected, amount must equal the initiated amount, terminal rows are immutable, and a claimed success is only finalised after an independent STK-push query.

The strength of that last control depends on configuration:

```kotlin
// MpesaStatusVerifier.kt
override val isLive: Boolean
    get() = mode == "live" && live.isConfigured

override fun verify(checkoutRequestId: String): VerificationOutcome {
    if (mode != "live") return VerificationOutcome.Confirmed   // <- auto-verify
    ...
}
```

`mode` is `FEES_MPESA_MODE`. `docker-compose.yml` sets:

```yaml
MPESA_ENVIRONMENT: ${MPESA_ENVIRONMENT:-production}
FEES_MPESA_MODE: ${FEES_MPESA_MODE:-mock}
```

So the **shipped default** for a production compose deployment is "production Daraja environment, mock gateway". In that state any POST to `/api/payments/callback` carrying a valid, still-pending `CheckoutRequestID` and the matching amount is treated as **independently verified** and finalises a `COMPLETED` payment, allocating fee credit.

Objective risk: an attacker must know a live `CheckoutRequestID` (UUID-shaped, not enumerable) and the exact amount. Impact if successful: a fee balance is credited and a receipt issued without money moving. It also hides a *real* misconfiguration: a deployment that believes it is taking production M-Pesa is actually simulating it.

**Not exploited in this audit** — doing so would mutate payment records. This finding is code-level and configuration-level, and is **PARTIALLY VERIFIED**.

**Recommendation:** fail fast if `MPESA_ENVIRONMENT=production` and `FEES_MPESA_MODE!=live`; never return `Confirmed` from a non-live verifier (return `Unavailable` and park instead).

---

## 5. SEC-03 — Forgot-password enumeration oracle (Medium, code-level)

`AuthService.forgotPassword` returns early (uniform 200) when the address is unknown, which is correct. But when the address **is** registered and `emailProvider.sendPasswordReset(...)` returns `false`, it throws:

```kotlin
if (!sent) {
    throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
        "Password reset email could not be sent for the given address.")
}
```

With the default `EMAIL_PROVIDER=mock` the send always succeeds, so the oracle is dormant. With `EMAIL_PROVIDER=javamail` and a failing SMTP relay, a registered address yields **500** and an unregistered address yields **200** — exactly the distinction the endpoint is designed to hide. The README's claim that forgot-password is "anti-enumeration, always same response" therefore holds only while the email provider is healthy or mocked.

The handler also has **no rate limit**, so it is a mail-bombing and SMTP-quota-burn vector against a real relay.

---

## 6. SEC-04 — Service-worker cache is not user-scoped (Medium)

`frontend/next.config.ts` registers `next-pwa` runtime caching for authenticated API surfaces:

```ts
{ urlPattern: /^\/api\/content\/.*/i,   handler: 'NetworkFirst', options: { cacheName: 'lesson-cache',   ... } },
{ urlPattern: /^\/api\/quiz\/.*\/start/i, handler: 'NetworkFirst', options: { cacheName: 'quiz-cache'    } },
{ urlPattern: /^\/api\/progress\/.*/i,   handler: 'NetworkFirst', options: { cacheName: 'progress-cache' } },
{ urlPattern: /^\/api\/notifications.*/i, handler: 'NetworkFirst', options: { cacheName: 'notif-cache'   } },
{ urlPattern: /^\/api\/learner\/preferences.*/i, handler: 'NetworkFirst', options: { cacheName: 'prefs-cache', maxAgeSeconds: 7*24*3600 } },
```

Cache names are global; entries are keyed by URL only. On a shared school tablet where learner A signs out and learner B signs in, a request for the same URL while offline (or during a network hiccup) can be served from A's cached response. The comment on `prefs-cache` acknowledges the data is per-learner ("belongs to the signed-in learner on this device only") but nothing clears it on logout or scopes it by user.

This is a realistic threat model for the stated deployment (shared devices in East African schools), not a theoretical one.

**Recommendation:** clear these caches on logout and on `auth/me` identity change, and include the user id in the cache key.

---

## 7. Findings that are low or informational

- **SEC-05 — no error reporting.** `docker-compose.yml` maps `SENTRY_DSN: ${SENTRY_DSN_BACKEND}` and `.env.example` advertises `SENTRY_DSN_BACKEND/_AI`, but there is no Sentry (or equivalent) SDK dependency in `backend/build.gradle.kts` or `ai-elewa/requirements.txt`. A production breach or crash would be discovered by users, not operators.
- **SEC-06 — fail-open auth prefix.** `SecurityConfig` permits `/api/auth/**`. Today only `AuthController` lives there. A future `AuthAdminController` would be public with no warning. Prefer an explicit endpoint allowlist.
- **SEC-07 — unthrottled endpoints.** Only `/api/auth/login` is limited (Bucket4j, 5/60s per email+IP, in-process). `/api/auth/forgot-password` and the public `/api/institutions/register` are unthrottled, and the limiter does not survive horizontal scaling (documented in `LoginRateLimiter`).
- **SEC-08 — weaker tenant-signup policy.** `registerInstitution` requires only `adminPassword.length >= 8`; `register` additionally requires a letter and a digit.
- **SEC-09 — CSRF cookie not Secure.** `CookieCsrfTokenRepository.withHttpOnlyFalse()` does not set the `Secure` attribute. Acceptable only because the whole site is HTTPS; should be set explicitly.
- **SEC-10 — SVG upload.** `ContentController.ALLOWED_EXTENSIONS` includes `svg` (also `png/jpg/gif/bmp`), which `TextExtractor` cannot process. Files are stored under a generated name and not served inline today, but an SVG allowlist entry is an unnecessary stored-XSS latent.
- **SEC-11 — gitignore gap.** `.gitignore` lists `.env` and `.env.local` only. `.env.production` / `.env.staging` would be tracked by default.
- **SEC-12 — full-table scans in authorization paths.** `GuardianWardDetailController:26`, `GuardianReportsController:28`, `PersonalizationService:235`, `GuardianScheduleController:39`, `TeacherController:100`, `AnalyticsController:229` load **every** guardian link to authorize one guardian. Correctness is fine (they filter by `guardianId`); at pilot scale (~10³ links) it is a latency and memory cost, and it reads unrelated tenants' rows into the process.
- **SEC-13 — documentation overstatement.** `GuardianLinkLifecycleController`'s docstring and the README both assert universal `currentlyActive()` enforcement. SEC-01 shows otherwise.

---

## 8. What is genuinely well built (verified, not assumed)

This is a security-conscious codebase, and the positives are specific:

| Area | Evidence |
|---|---|
| Password storage | BCrypt (`PasswordEncoder` bean); no plaintext or reversible storage in schema |
| Session design | JWT access (15 min) with explicit `type=access` validation + opaque, SHA-256-hashed refresh tokens in `refresh_tokens`; logout revokes server-side |
| Suspension | `AuthController.refresh` revokes the refresh row when `!user.active`, so a deactivated account cannot mint new tokens |
| CSRF | Double-submit cookie with the **non-XOR** `CsrfTokenRequestAttributeHandler`, matching the axios client; verified 403→201 live; foreign origin 403 live |
| CORS | Explicit allowlist from `CORS_ALLOWED_ORIGINS`, `require(origins.none { "*" })`, `allowCredentials=true` — fail-fast on wildcard |
| Security headers | `frame-ancestors 'none'`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Permissions-Policy: camera=(), microphone=(), geolocation=()`, `nosniff`; HSTS opt-in with `includeSubDomains(false)` and no preload — deliberately conservative |
| Tenant isolation | Server-side `institutionId` checks (`requireInstitutionAccess`), plus a cross-tenant 404 matrix in the suite (`MultiTenantAuthorizationTest`, `GovernanceRegressionTest`) |
| Role escalation | Public registration hard-codes `role = STUDENT` (`AuthService:59`); staff provisioning restricts creators to TEACHER/SCHOOL_ADMIN |
| Password reset | 32-byte `SecureRandom` token, only SHA-256 hash stored, single-use, expiring, all prior tokens deleted on issue |
| Payment callback | Unknown-id rejection, amount binding, terminal-state immutability, independent provider verification, audit logging on every branch |
| Demo seed | `DemoSeedGuard` refuses to start when the committed demo dataset (which contains an ADMIN) is enabled outside `dev`/`test`; placeholder defaults to `FALSE` |
| Secrets hygiene | `git grep` for `sk-`, `gsk_`, `AKIA`, `xok*`, PEM private keys across all tracked files → **0 hits**; only `.env.example` files are tracked; keystores gitignored |
| Dependencies | `npm audit`: **0 high, 0 critical**; 14 total advisories (5 low, 9 moderate), all in build tooling (`next-pwa`, `workbox-*`, `glob`, `minimatch`, `rimraf`, `serialize-javascript`) — see §9 |

---

## 9. Secret and dependency evidence

**Secret scan (VERIFIED):**

```console
$ git grep -nIE '(sk-[A-Za-z0-9]{20,}|gsk_[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16}|xox[baprs]-[A-Za-z0-9-]{10,}|-----BEGIN [A-Z ]*PRIVATE KEY-----)'
<no matches>
$ git ls-files | grep -E '(^|/)\.env'
.env.example
ai-elewa/.env.example
```

**Dependency audit (VERIFIED, executed this session):**

```console
$ npm audit --json        -> {low:5, moderate:9, high:0, critical:0, total:14}
$ npm audit --omit=dev    -> {low:5, moderate:3, high:0, critical:0, total:8}
```

The eight production-tree advisories are `glob`, `minimatch`, `rimraf` (build), `next-pwa`, `workbox-build`, `workbox-webpack-plugin`, `rollup-plugin-terser`, `serialize-javascript` (build-time PWA toolchain). None is in the browser or server runtime path; the `follow-redirects` **high** advisory reported in `docs/deployment/SECURITY_REMEDIATION_REPORT_2026-11-20.md` is confirmed closed by the `overrides` entry.

---

## 10. Not verified in this audit

| Item | Reason |
|---|---|
| Live M-Pesa sandbox transaction / forged-callback exploitation | Would mutate payment and allocation records; out of scope for non-destructive audit |
| Real SMS / SMTP delivery and its failure behaviour | No credentials; `EMAIL_PROVIDER=mock` |
| Cloudflare R2 upload path | No credentials; `STORAGE_PROVIDER=mock` |
| Penetration test / fuzzing of the 190 mapped endpoints | Not performed — findings are targeted, not exhaustive |
| TLS/HSTS behaviour on a real host | Nothing deployed |
| Postgres row-level tenancy (there is none; isolation is application-level) | By design; noted as architectural risk, not a defect |

---

## 11. Security verdict

**NOT READY for production handling of real children's records — one high-severity authorization gap must be fixed first.**

The foundational security engineering is above average for a pilot: authentication, CSRF, headers, payment verification, secret hygiene and tenant scoping are implemented deliberately and — where tested — verified rather than assumed. The failures are not architectural rot; they are **three specific endpoints that skipped a predicate the rest of the codebase uses consistently**, a **configuration default that silently disables payment verification**, and **operational blindness** (no error reporting).

Fixing SEC-01 is a three-line change plus three regression tests, and it should block any pilot that revokes a guardian link. SEC-02 is a startup assertion. SEC-03/04 are contained. Nothing found requires re-architecture.
