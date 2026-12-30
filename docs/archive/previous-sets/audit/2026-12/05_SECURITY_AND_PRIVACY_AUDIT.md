# 05 — SECURITY AND PRIVACY AUDIT

> Scope: release-critical authorization, authentication, request hardening, children's data,
> dependency posture. Findings are evidence-backed; nothing here is copied from a prior report
> without the "inherited" label.

## 1. Verified in this audit (positive findings)

| Control | Evidence | Result |
|---|---|---|
| AI service internal auth is **fail-closed** | `POST /ai/simplify/text` with no `X-Internal-Key` → **401**; `GET /docs` → **401**; with key → **200** | ✅ PASS. The historical P0 fail-open is genuinely closed in the running code. |
| CSRF double-submit enforced on mutations | `POST /api/auth/logout` without `X-XSRF-TOKEN` → **403**; with it → **200** | ✅ PASS |
| Session destruction on logout | `GET /api/auth/me` after CSRF-authenticated logout → **401** | ✅ PASS |
| RBAC has no learner path to privileged surfaces | Learner → `/api/guardian/wards` **403**; learner → `/api/institutions/1/students` **403** | ✅ PASS |
| CORS allowlist is exclusive | Allowlisted origin → `200` + `Access-Control-Allow-Origin` + `Allow-Credentials: true`; `Origin: http://evil.example` → **403, no ACAO** | ✅ PASS |
| Unauthenticated access to protected resources | `GET /api/guardian/wards` → **401** | ✅ PASS |
| Demo-seed gate closed on prod | Fresh prod DB: `users = 0`; `student@elekeza.app` login → **401** | ✅ PASS. No committed demo administrator on a production host. |
| No secrets in tracked files | `git ls-files` shows only `.env.example`, `ai-elewa/.env.example`, `docs/operations/ELEKEZA_STAGING_ENV_TEMPLATE.env`. A targeted grep for `sk_live`, `AKIA…`, PEM private keys returns **only detection regexes inside archived audit scripts**, no values. | ✅ PASS |
| Guardian data isolation (release-critical) | `GuardianRevocationAuthorizationTest` **13/13** — cross-family probes, revoked/expired/deactivated links, admin-without-link, learner-probing-own-id all denied; denied bodies asserted not to contain the learner's name or email | ✅ PASS |
| No fake AI success | Invalid provider key → `422 SCHEMA_INVALID`, `retried: true`, learner-safe message; no fabricated lesson | ✅ PASS (honest degradation) |
| Tutor refuses without context | `POST /api/tutor` without a lesson → `400 "No lesson in context"` | ✅ PASS |

### The guardian revocation question, answered directly

A revoked guardian **cannot** retrieve learner information through any of the tested channels:

- **Existing sessions** — tests reuse the *same* access cookie across revocation; all audited
  endpoints return **403** (list endpoints return the ward list without that learner).
- **Previously issued tokens** — revocation is evaluated from persisted `guardian_links`
  (`is_active`, `revoked_at`, `expires_at`) on **every request**, not from JWT claims. A still-valid
  JWT therefore carries no ward access.
- **Cached records** — the authorization decision is made server-side per request; no client cache
  can extend access.
- **Direct API requests / alternative endpoints** — all three originally vulnerable endpoints
  (`/wards/{id}`, `/reports`, `/wards/{id}/learning-support`) plus `/api/analytics/guardian` are
  asserted 403/censored after revocation.
- **Mobile application requests** — the mobile shell uses the same API and the same server-side
  check; no separate authorization path exists.

## 2. Findings requiring action

### S-01 — P2 — 10 dependency advisories, incl. 1 critical and 1 high

- **Evidence:** `npm audit --omit=dev --json` → `total 10 (critical 1, high 1, moderate 3, low 5)`,
  saved at `artifacts/audit-2026-12/npm-audit.json`.
- **Packages:** `cross-spawn` (**critical**, command injection when spawning batch files on Windows;
  argument injection via backslashes), `tar` (**high**, symlink containment bypass / PEND imbalance),
  `glob` (moderate), `minimatch` (moderate), `terser` (moderate, sourcemap source disclosure).
- **All ten are transitive (`direct=false`) and are build/tooling packages**, not code shipped to a
  learner's browser. The critical/high issues require an attacker to influence files or arguments
  processed by the build toolchain.
- **Not fixed here, deliberately:** every one reports `fixAvailable`, but `npm audit fix` would
  rewrite `package-lock.json` across many transitive packages. That must be followed by a full
  re-verification (`tsc`, Vitest, `next build`, E2E) to rule out a Next 16 / webpack regression,
  which is a separate, reviewable change.
- **Recommended action:** `cd frontend && npm audit fix` (no `--force`), then re-run
  `npx tsc --noEmit && npx vitest run && npm run build`, review the lockfile diff, commit separately.

### S-02 — P2 — No centralized security-event logging

- Auth failures, CSRF rejections and revoked-guardian denials are not emitted as structured
  security events. Request correlation exists (`RequestCorrelationFilter`, `requestId` in the log
  pattern), but there is no dedicated security channel. For a children's-data platform this should
  exist before revenue. **Inherited finding, still open.**

### S-03 — P2 — In-process rate limiting

- Bucket4j 5/60s per email+IP is held in process memory; it resets on restart and does not hold
  across instances. Redis is provisioned in `docker-compose.yml` but **not consumed by any backend
  code** (verified). Acceptable for a single-instance pilot; blocking for horizontal scale.

### S-04 — P3 — CSP is `frame-ancestors` only

- Full `Content-Security-Policy` is not deployed (Next inline scripts make a strict policy work to
  design). `X-Frame-Options: DENY`, `nosniff`, `no-referrer` are present. **Inherited, still open.**

### S-05 — P3 — Upload validation is extension + declared MIME

- 10 MB cap, extension allow-list, declared-type check, path-traversal-safe storage names. No deep
  content sniffing. **Inherited, accepted for pilot.**

### S-06 — P3 — M-Pesa callback edge signature verification is a deployment obligation

- The callback is intentionally public (Safaricom ack shape) and idempotent, with amount binding and
  replay rejection in code. Edge/signature verification must be added with real credentials.
  **Inherited, still open.**

## 3. Children's data and Kenyan data-protection posture

| Requirement | State |
|---|---|
| Purpose limitation / consent records | Consent, erasure and retention module present (`privacy` package, `V21`), covered by the green backend suite |
| Guardian-mediated access | Enforced server-side via active links; verified 13/13 |
| Learner-to-learner isolation | Learner role denied guardian and admin surfaces (403) |
| Minimisation in AI calls | Documented: personalization path sends neutral learner context + content text only. **Legacy content pipeline still forwards school-recorded SNE profile in real mode** — a documented deployment item, not remediated |
| Per-learner deletion / right to erasure at scale | **Not implemented.** Account-level erasure exists; a full per-learner deletion workflow is documented as a must-have before scale and remains **open** (inherited) |
| Logging of personal information | Code-audited as excluding passwords/tokens/secrets/learner content (inherited); not re-audited line-by-line here |
| Real learner data in demos | Demo seed is gated and off in prod (verified `users=0`). No real learner data exists in this repository (no CSV corpus — see D-08) |

**Data-protection caution:** this audit did not perform a formal Kenya Data Protection Act 2019
compliance assessment. The controls above are engineering controls; a legal/compliance review of the
registration as a data controller, the child-consent model and cross-border AI processing is
**outside this audit's authority** and is required before production.

## 4. Security summary

- **No open P0 or P1 security defect was found in the running code.** The one P0 found in this audit
  (D-01) was an availability/usability blocker, not an exposure: the prod profile refused to start.
- The historically reported P0 (AI fail-open) is **confirmed fixed and fail-closed**, live-verified.
- Guardian authorization revocation — the mission's stated release-critical item — **passes** all 13
  regression tests including cross-family, expired, deactivated and re-link cases.
- Residual risk is concentrated in: dependency tooling (S-01), observability (S-02), single-instance
  rate limiting (S-03), the legacy SNE-profile forwarding into the real content pipeline, and the
  missing per-learner deletion workflow.
