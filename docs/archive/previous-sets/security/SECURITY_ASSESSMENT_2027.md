# SECURITY, PRIVACY AND COMPLIANCE ASSESSMENT

**Date:** 2026-12-13 · **Scope:** backend, frontend, AI service, deployment configuration
**Method:** source inspection, configuration inspection, existing test results, prior live probes.
No penetration test was executed. No production system was touched.

**No secret value appears in this document.** Findings name the file, line and variable only.

## 1. Verdict

| Question | Answer |
|---|---|
| Can the platform be demoed safely to a school? | **Yes**, on a local or controlled host, with seed data. |
| Can it hold real child data today? | **Not yet.** Three items must close first: SMTP account recovery, per-learner erasure policy, ODPC registration and a signed DPA. |
| Are secrets committed? | **No.** No tracked `.env`, keystore or PEM. |
| Is the AI service protected? | **Yes.** Fail-closed shared-key middleware. |
| Is tenant isolation enforced? | **Yes in the code paths reviewed** (guardians, classes, messaging, analytics). Not proven by a cross-tenant browser test. |

## 2. Authentication and sessions

| Control | State | Evidence |
|---|---|---|
| Password hashing | BCrypt via Spring Security | `SecurityConfig` |
| Session transport | HttpOnly cookies (`elekeza_access`, `elekeza_refresh`) | `AuthController` |
| Access token lifetime | Short-lived JWT; refresh rotation | `AuthController`, `RefreshToken` |
| Cookie flags | `Secure` in prod (`SECURE_COOKIES=true`), `SameSite` set | `application-prod.yaml` |
| CSRF | Double-submit cookie, enforced on mutating routes | `SecurityConfig`; logout without header returns 403 (prior live check) |
| Login rate limit | Bucket4j, 5 attempts / 60 s per email+IP; dev profile raises it | `auth/LoginRateLimiter.kt` |
| Logout | Destroys session and refresh token | prior live check |
| Account lockout across instances | **No** — in-process buckets | `LoginRateLimiter.kt` note |

**Risk:** rate limiting resets per backend instance. Acceptable for one instance. Must move to a
shared store before horizontal scaling.

## 3. Authorization and tenancy

| Area | Control | State |
|---|---|---|
| Route roles | Explicit route rules in `SecurityConfig` + `@PreAuthorize` | Present |
| Guardian access | Derives from persisted `guardian_links` on every request | 13/13 tests green |
| Guardian revocation | Effective without re-login; same cookie denied | 13/13 tests green |
| Messaging | Guardian↔teacher scoped by institution; cross-tenant 403 | `MessageController.sameInstitution`, `guardianInstitutionId` |
| Class management | Actor's institution only; other-school learner returns 404 | `ClassManagementService.requireClass` |
| Analytics | Ward feed gated by guardian access service | prior audit |
| Platform admin | Separate `ADMIN` role; no institution binding | `SecurityConfig` |
| Cross-tenant E2E proof | **Not run** | — |

**Residual risk:** authorization logic is distributed across controllers. A single authority layer
would be safer. Do not refactor during the pilot; add a route-by-route test instead.

## 4. Secrets

| Finding | File / line | Variable | Severity |
|---|---|---|---|
| Dev fallback JWT secret | `backend/src/main/resources/application-dev.yaml:35` | `JWT_SECRET` | Low (dev only) |
| Dev fallback AI internal secret | `application-dev.yaml:44` | `AI_INTERNAL_SECRET` | Low (dev only) |
| Docker profile fallback JWT secret | `application-docker.yml:46` | `JWT_SECRET` | **Medium** — a weak default can reach a compose deployment |
| Prod requires JWT secret | `application-prod.yaml:54` | `JWT_SECRET` | Good — no default |
| Prod requires AI secret | `application-prod.yaml:38` | `AI_INTERNAL_SECRET` | Good |
| M-Pesa mode defaults to live | `application-prod.yaml:83` | `MPESA_MODE` | **Medium** — a missing variable tries live mode instead of failing closed |
| Test M-Pesa secret | `application-test.yml:31` | `MPESA_CONSUMER_SECRET` | None (test) |
| Tracked `.env` files | none | — | None found |
| Keystores / PEM | none tracked | — | None found |

**Actions:**
1. Remove the fallback in `application-docker.yml`; require `JWT_SECRET`.
2. Change the prod M-Pesa default to `mock`, or fail fast when `MPESA_MODE=live` and credentials
   are absent (preferred).
3. Rotate the JWT secret before the first real school, so no development token can validate.

## 5. AI service security

| Control | State | Evidence |
|---|---|---|
| Shared-key auth | Fail-closed: empty `INTERNAL_SECRET` authenticates nobody | `ai-elewa/security.py` |
| Constant-time compare | `hmac.compare_digest` | same |
| Exempt path | Only `/health` | same |
| Docs exposure | `/docs` requires the key | prior live probe returned 401 |
| Provider key handling | Server-side env only; never sent to the browser | `config.py`, backend proxy |
| Learner data in logs | Not verified end-to-end; `structlog` configured | **Open** |
| Prompt injection | No dedicated mitigation found | **Open** — add system-prompt guard and output validation |
| Cost control | No hard token budget per school | **Open** |

The backend never exposes the AI provider key to the client. Tutor calls are proxied. Good.

## 6. Payments

| Control | State |
|---|---|
| STK push initiation | Implemented (`MpesaService`) |
| Callback authenticity | Daraja callbacks are **unsigned**; no HMAC exists in the contract |
| Mitigation in code | Payment is credited only after a status query confirms success; duplicate callbacks cannot reopen terminal rows; amount must match |
| Edge mitigation | Callback IP allowlist (documented in the deleted `PAYMENT-EDGE-ALLOWLIST-OPERATIONS.md` — **restore it**) |
| Live credentials | Absent. Live payments are not possible today |
| Reconciliation job | Implemented (`MpesaReconciliationService`) |

Do not accept real money until the allowlist is applied at the edge and one sandbox payment is
reconciled end-to-end.

## 7. File uploads and storage

| Control | State |
|---|---|
| Type and size checks | Present in content upload path; not re-executed |
| Malware scanning | **Absent** |
| Storage | Local disk by default; R2 when configured |
| Public access | Not verified |

Uploads must be scanned and stored outside the web root before a school uploads real documents.

## 8. Audit and monitoring

| Control | State |
|---|---|
| Audit log table and API | Present (`AuditLogController`) |
| Erasure evidence rows | Present (`data_erasure_log`) |
| Retention runs evidence | Present (`retention_runs`) |
| Structured security logging | **Partial** — no central sink |
| Error tracking | **Absent** until Sentry DSN is set |
| Alerting | **Absent** |

## 9. Child data protection (Kenya)

| Requirement | State |
|---|---|
| ODPC controller/processor registration | **Not done** (external) |
| DPIA | **Not written** — template in the commercial pack |
| Verifiable guardian consent | Consent records exist (`V21`); guardian identity verification path needs review |
| Privacy notice | Internal doc exists; public notice needed |
| Data Processing Agreement | Template in the commercial pack |
| Retention and deletion | Account-level erasure implemented; **per-learner deletion missing** |
| Data export | Not verified |
| Incident response | Policy template in the commercial pack; no on-call process |
| Vendor register | Needed for Render, Netlify, Groq, Safaricom, Africa's Talking, Cloudflare |

The Children Act 2022 and the Data Protection Act 2019 both apply. Legal review is required. This
document is not legal advice.

## 10. Prioritised actions

| # | Action | Severity | Effort |
|---|---|---|---|
| 1 | Configure SMTP and prove password reset | High | 3 h |
| 2 | Remove the `application-docker.yml` JWT fallback | Medium | 15 min |
| 3 | Make prod M-Pesa fail closed when live credentials are missing | Medium | 1 h |
| 4 | Add per-learner erasure with audit evidence | High | 2–3 days |
| 5 | Apply and document the Daraja callback IP allowlist | High | 2 h |
| 6 | Add malware scanning to uploads | Medium | 1 day |
| 7 | Add token budget and prompt-injection guard to the AI service | Medium | 2 days |
| 8 | Add Sentry and one alert route | Medium | 3 h |
| 9 | Write the DPIA and register with ODPC | High (legal) | external |
| 10 | Add a shared rate-limit store (or remove multi-instance plans) | Low | 1 day |
| 11 | Add `LICENSE` and third-party licence inventory | Medium (commercial) | 2 h |
| 12 | Run `npm audit fix` and re-verify the build | Medium | 2 h |

## 11. What is genuinely good

- AI fail-closed auth, proven by probe and by code.
- CSRF and CORS are explicit, not framework defaults.
- Guardian revocation is server-side and immediate.
- Demo seed is gated off in production.
- Erasure keeps an evidence row without PII and revokes every token and link.
- No secrets in git history that this pass could find.
