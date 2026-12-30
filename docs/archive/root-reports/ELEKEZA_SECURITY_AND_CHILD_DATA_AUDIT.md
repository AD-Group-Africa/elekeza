# ELEKEZA — SECURITY AND CHILD DATA AUDIT

**Date:** 14 December 2026
**Scope:** authentication, authorization, tenant isolation, learner data access, audit trails,
uploads, sensitive exposure, backup, consent, retention
**Classification vocabulary:** VERIFIED WORKING · VERIFIED INCOMPLETE · VERIFIED BROKEN ·
NOT IMPLEMENTED · NOT TESTED · BLOCKED BY EXTERNAL DEPENDENCY

> **This is an engineering review, not a legal compliance assessment.** Passing tests do not make
> Elekeza compliant with the Kenya Data Protection Act or any other law. A qualified review is
> required before real child data is processed.

---

## 1. Summary

The security design is coherent and the automated evidence is strong: JWT cookies, rotating hashed
refresh tokens, server-side tenancy, fail-closed AI authentication, CSRF on mutating requests,
revocation that takes effect on the next request, and a privacy module with consent, erasure and
retention. The backend suite (433 tests) includes adversarial tests for cross-tenant access and
guardian revocation, and all pass.

The weaknesses are **operational and lifecycle**, not broken access control:

- Account recovery is inert without SMTP.
- Audit logging is best-effort and asynchronous.
- Rate limiting is in-process only, and password reset has no limiter.
- There is no per-learner deletion path and no data export.
- The release is not traceable because of the uncommitted working tree.

No test was able to show a learner, guardian or teacher reading another tenant's data.

---

## 2. Authentication — VERIFIED WORKING

| Control | Implementation | Evidence |
|---|---|---|
| Password storage | BCrypt | Code inspection; tests |
| Access token | JWT, HMAC-SHA256, 15 min, `elekeza_access` httpOnly cookie | Live login set the cookie |
| Refresh token | Opaque, SHA-256 hashed, rotated on use, revoked on logout | `JwtTokenTypeTest`, `PasswordResetLifecycleTest` |
| Deactivated accounts | Rejected at login **and** on every request because `JwtAuthFilter` reloads the user and checks `active` | Code inspection |
| Role changes | Also take effect immediately because the role comes from the database row, not the token claim | Code inspection |
| Password policy | Minimum 8, letter and digit | `AuthService` |
| Login failures | Uniform 401 message, no user enumeration | `AuthAndInputSecurityTest` |
| Login rate limit | Bucket4j, 5 attempts / 60 s per email+IP, in-process | Tests; configuration |
| CSRF | Double-submit cookie enforced on mutating requests | Live: multipart import without the header returned 403 `ACCESS_DENIED`; logout without header 403 in tests |
| Refresh-token reuse | Rejected 401 | Tests |
| Cookies | httpOnly; `Secure` true in prod; access `SameSite=Lax`, refresh `Strict` | Configuration |

**Verified live:** all five demo accounts signed in except the documented `superadmin@elekeza.app`,
which the dev profile does not create.

---

## 3. Authorization and tenant isolation — VERIFIED WORKING

Live denials observed:

| Attempt | Result |
|---|---|
| Learner → `GET /api/institutions/1/students` | **403** |
| Learner → `GET /api/guardian/wards` | **403** |
| Guardian → `GET /api/institutions/1/students` | **403** |
| Teacher → `GET /api/institutions` (platform list) | **403** |
| Anonymous → `GET /api/progress/dashboard` | **401** |
| School admin → `/api/analytics/admin/overview` (platform ADMIN only) | **403** |

Server-side pattern:

- `SecurityConfig` sets request-level roles; controllers add `@PreAuthorize`; services re-derive
  institution and ownership.
- `ContentAccessGuard` allows the owner, platform ADMIN, an assigned learner, or staff of the
  owning institution only.
- `GuardianAccessService` derives access from the **persisted** link on every request
  (`is_active`, `revoked_at`, `expires_at`). Absence of a link is denial, and there is no role
  bypass.
- 13/13 guardian revocation tests pass using the same cookie before and after revocation.

Automated coverage: `MultiTenantAuthorizationTest`, `GuardianRevocationAuthorizationTest`,
`ContentAuthorizationTest`, `MasteryAuthorizationTest`, `SupportAuthorizationTest`,
`GuardianAnalyticsAuthorizationTest`, `DeadlineAuthorizationTest`.

One inconsistency, not a vulnerability: `SecurityConfig` permits SCHOOL_ADMIN on
`/api/analytics/admin/overview`, while the controller requires ADMIN. The stricter rule wins.

---

## 4. Child / learner data — VERIFIED WORKING with lifecycle gaps

| Question | Answer | Evidence |
|---|---|---|
| Can a learner see another learner? | No | Tests |
| Can a guardian see a non-linked child? | No | 13/13 revocation tests; live 403 |
| Can a teacher read another school's learners? | No | Tenancy tests |
| Is disability data treated as support needs? | Yes — no diagnosis language; blacklist on AI/summary output | Code and tests |
| Is SNE data sent to the AI provider? | Personalization path sends a neutral context; the legacy content pipeline forwards the school-recorded SNE profile in real mode (documented deployment item) | Code inspection |
| Is learner data used for model training? | No training exists in this repository | Repository inspection |
| Are logs free of learner content? | Chat content is never stored by the tutor; audit detail stores action + lesson title + user id | Code inspection |
| Is there consent capture? | Yes — V21 consent records, guardian link required to consent for a child | `PrivacyConsentErasureRetentionTest` |
| Is there erasure? | Yes — anonymises the account, revokes links, withdraws consent, deletes tokens | Code inspection; tests |
| Is there per-learner deletion? | **No** | Known gap |
| Is there data export? | **No** | Data audit DI-09 |
| Is retention scheduled? | Yes — daily jobs for audit (90 days), withdrawn consents (730 days), tokens and notifications | `RetentionService` |

**Erasure is anonymisation, not deletion.** The `users` row survives with a hashed random password,
a synthetic email and the name "Erased account", because attendance and academic rows reference it.
The service documents this openly. Whether this satisfies a data-protection request is a legal
question, not an engineering one. Per-learner academic deletion has no path at all.

**No real child data was used in this audit.** All demo records are seeded or synthetic.

---

## 5. Sensitive information exposure

| Check | Result |
|---|---|
| Secrets committed to the repository | None found in inspected files; `.env` ignored; `.env.example` holds placeholders |
| Committed demo credentials | Bcrypt hashes and documented plaintext passwords for demo accounts exist in `V2__seed_demo.sql` and seed code. Acceptable only because seeding is gated to `dev`/`test`. |
| Demo-seed gate | `DemoSeedGuard` refuses to boot if seeding is enabled outside `dev`/`test`; `DemoSeedGuardTest` passes; prod defaults to FALSE |
| Stack traces to clients | Global handler returns generic JSON; no stack traces observed |
| Actuator | Only `/health`; details hidden |
| CORS | Explicit origin list; wildcard refused at startup; live evil-origin rejection covered by prior live evidence and by code |
| Security headers | CSP `frame-ancestors 'none'`, `Referrer-Policy: no-referrer`, `nosniff`, `X-Frame-Options: DENY`, `Permissions-Policy` denies camera/mic/location; HSTS opt-in and default true in prod |
| Upload storage | 10 MB cap, extension allow-list, UUID + flattened filename, absolute target path; path traversal tests pass |
| SQL injection | JPA repositories only; no raw SQL in the inspected paths |
| XSS | React escaping; no `dangerouslySetInnerHTML` in inspected learner flows |

---

## 6. Audit trail — VERIFIED INCOMPLETE

The `audit_logs` table and admin API exist, and actions are written for login-adjacent, admin,
privacy, tutor and staff events.

Weaknesses:

- `AuditLogService.log` is `@Async` and swallows exceptions after logging a warning. An audit write
  can fail without the request failing. That is a deliberate availability choice, but it means the
  trail is **best-effort**, not guaranteed.
- There is no centralised security-event stream (failed logins, denied access, integration
  failures) with alerting.
- Audit rows store `detail` strings that sometimes include an email address (staff creation). They
  are admin-only and purged after 90 days, but this is PII in the audit trail.
- Login success and failure recording must be confirmed per endpoint; the inspected service exposes
  `countRecentFailedLogins` but the recording site was not re-verified in this audit.

---

## 7. Rate limiting and abuse — VERIFIED INCOMPLETE

- Login: 5/60 s per email+IP, buckets in process memory. A restart clears them, and multiple
  instances do not share them.
- **Password reset has no rate limiter.** The response is uniform, so enumeration is limited, but
  an attacker can trigger reset emails repeatedly.
- Registration and import rely on role checks and size caps, not request rate limits.
- Redis is provisioned in Compose but not consumed by backend code.

---

## 8. Backup and recovery — NOT TESTED

- `scripts/db-backup.sh` (pg_dump, restore-list verification, retention) and
  `scripts/db-restore-drill.sh` exist.
- No drill was executed in this audit. Prior audit evidence records a pass; that is inherited
  evidence, not re-verified here.
- Off-site backup storage is an operator obligation and is not configured in the repository.

---

## 9. Findings by severity

### Critical
None found that exposes learner data across tenants or bypasses authentication.

### High

| ID | Finding | State |
|---|---|---|
| SEC-H1 | Account recovery is inert without SMTP: the reset token is created and the mock provider returns success, but no email leaves the host | BLOCKED BY EXTERNAL DEPENDENCY (operational P1) |
| SEC-H2 | No per-learner deletion workflow; erasure anonymises the account but academic rows remain | NOT IMPLEMENTED |
| SEC-H3 | Repository is not traceable: 304 uncommitted changes and `README.md` absent from HEAD, so the audited code is not the committed code | VERIFIED BROKEN (release integrity) |

### Medium

| ID | Finding | State |
|---|---|---|
| SEC-M1 | Audit logging is asynchronous and failure-tolerant; no central security-event log or alerting | VERIFIED INCOMPLETE |
| SEC-M2 | Rate limiting is in-process and absent on password reset | VERIFIED INCOMPLETE |
| SEC-M3 | CSP covers only `frame-ancestors`; no script/style policy | VERIFIED INCOMPLETE |
| SEC-M4 | Committed demo credentials exist; safety depends on the profile-name guard | VERIFIED WORKING with residual risk |
| SEC-M5 | No data export, so portability is unmet | NOT IMPLEMENTED |
| SEC-M6 | M-Pesa callback authenticity rests on payload validation; live edge signature verification is a deployment obligation | BLOCKED BY EXTERNAL DEPENDENCY |
| SEC-M7 | Personalization AI path is neutral, but the legacy content path forwards the SNE profile in real mode | VERIFIED INCOMPLETE |

### Low

| ID | Finding | State |
|---|---|---|
| SEC-L1 | Docs say `POST /api/auth/csrf`; it is `GET` | VERIFIED BROKEN (documentation) |
| SEC-L2 | `PORT` is ignored; a changed port silently routes nowhere | VERIFIED INCOMPLETE |
| SEC-L3 | Analytics overview has a filter/method role mismatch | VERIFIED INCOMPLETE |
| SEC-L4 | Upload content sniffing is extension + declared type only | VERIFIED INCOMPLETE |

---

## 10. Pilot prerequisites (security)

1. Configure SMTP and test one real password reset end to end. Without this, a pilot user who
   forgets a password is locked out.
2. Decide and document the per-learner deletion policy with a privacy adviser.
3. Move rate limiting to a shared store before any multi-instance deployment.
4. Add structured security-event logging and an alert channel.
5. Add a full Content-Security-Policy once inline-script requirements are known.
6. Configure off-site backups and run the restore drill.
7. Obtain a qualified data-protection review for consent wording, retention and erasure.
8. Do not enable demo seeding on any host reachable from the internet.

No claim of legal compliance is made on the basis of these tests.
