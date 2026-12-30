# Elekeza Security and Dependency Report

**Date:** 2026-12-19
**Repository:** `consolidation/2026-11-19` @ `6247791e8feda831bea3ca77f6cbdfc50d2bb37d`

---

## 1. npm Vulnerabilities (15 total)

All 15 vulnerabilities are in **dev dependencies** (`--omit=dev` excludes them from production). None are in production runtime code. They affect the build pipeline.

| # | Severity | Package | Direct/Transitive | Reachable in prod? | Remediation | Breaking risk |
|---|---|---|---|---|---|---|
| 1 | Critical | cross-spawn (via @capacitor/cli, eslint) | Transitive | No (build-time) | Upgrade @capacitor/cli or eslint | Medium |
| 2 | High | glob (via next-pwa, clean-webpack-plugin) | Transitive | No (build-time) | Upgrade next-pwa | High (PWA config) |
| 3-15 | Moderate/Low | Various transitive deps | Transitive | No (build-time) | Review individually | Low-Medium |

**Final status:** Documented; not remediated. All are build-time only. Remediation recommended before release but not blocking for internal verification.

## 2. Backend Dependencies

- **Tool:** Gradle (wrapper at `backend/gradlew`)
- **Scan:** NOT PERFORMED (Gradle daemon issues in this environment)
- **Dependencies:** Kotlin 1.9.23, Spring Boot 3.2.4, Spring Security, Spring Data JPA, Flyway, Spring Mail, Actuator, Bean Validation, aws-sdk-s3 2.25.60, aws-sdk-s3-presigner, url-connection-client
- **Status:** No CVE audit performed. Recommend running `./gradlew dependencyCheckAnalyze` or OWASP Dependency-Check before release.

## 3. AI Dependencies

- **Tool:** pip
- **Scan:** `pip check` passed; no broken requirements
- **Dependencies:** FastAPI, provider adapters (Groq/OpenAI/Anthropic/Google), Tesseract OCR
- **CVE audit:** NOT PERFORMED
- **Status:** No broken requirements; CVE audit recommended before release.

## 4. Security Findings

### 4.1 Authentication and session management

| Finding | Status | Evidence |
|---|---|---|
| JWT access token (15 min) + refresh cookie (7 days, hashed) | Verified | AuthController, AuthService, SecurityConfig |
| CSRF protection on writes | Verified | SecurityConfig CSRF cookie/header |
| Login rate limiting | Verified | LoginRateLimitService, tests |
| Refresh-token revocation on password reset | Verified | PasswordResetLifecycleTest |
| Secure cookie config | Verified | application-prod.yaml `SECURE_COOKIES=true` |
| Session revocation via platform admin | Implemented | PlatformAdminController.revokeUserSessions |

### 4.2 Password reset

| Finding | Status | Evidence |
|---|---|---|
| Rate limits on forgot/reset | Verified | AuthController, tests |
| Uniform forgot-password response | Verified | No user enumeration |
| Refresh-token revocation | Verified | PasswordResetLifecycleTest |
| Cookie clearing | Verified | AuthController |
| Real SMTP delivery | BLOCKED | No credentials |

### 4.3 RBAC and tenant isolation

| Finding | Status | Evidence |
|---|---|---|
| Role checks (@PreAuthorize) | Verified | All controllers |
| Institution scoping | Verified | MultiTenantAuthorizationTest 11 |
| Guardian ward isolation | Verified | GuardianRevocationAuthorizationTest 13, live probe |
| School admin confined to institution | Verified | Live probe 25/25 |
| Platform admin role | Verified | @PreAuthorize("hasRole('ADMIN')") |
| No MFA/step-up for admin | NOT IMPLEMENTED | P1 finding |

### 4.4 IDOR and mass assignment

| Finding | Status | Evidence |
|---|---|---|
| Ownership checks in services | Verified | GuardianRelationshipTest, ContentAuthorizationTest |
| DTOs prevent mass assignment | Verified | Controller review |
| Tenant-scoped storage keys | Verified | ContentController, ContentStorageApiTest |

### 4.5 Payment and callback security

| Finding | Status | Evidence |
|---|---|---|
| Callback authentication | Implemented | MpesaService callback validation |
| Duplicate callback handling | Implemented | Idempotency key |
| Replay protection | Implemented | Timestamp validation |
| Transaction idempotency | Implemented | MpesaEntities unique constraints |
| School/learner matching | Implemented | Reconciliation service |
| Reconciliation queue | Implemented | PlatformAdminController, frontend tab |
| Live verification | BLOCKED | No Daraja credentials |

### 4.6 Upload validation and signed URLs

| Finding | Status | Evidence |
|---|---|---|
| MIME validation | Verified | ContentController, ContentUploadSecurityTest |
| File size limits | Verified | MAX_UPLOAD_BYTES config |
| Path traversal protection | Verified | ContentUploadSecurityTest (sanitizer replaces `..`) |
| Tenant-scoped keys | Verified | ContentController |
| Private objects by default | Verified | StorageProvider interface |
| Signed URL expiry | Verified (local) | CloudflareR2ProviderTest |
| R2 live verification | BLOCKED | No credentials |

### 4.7 Sensitive information in logs

| Finding | Status | Evidence |
|---|---|---|
| SMS recipient masked | Fixed | AfricaTalkingSmsProvider (no full phone numbers) |
| Raw provider response may contain data | Partial | SMS delivery ledger stores response |
| No secrets in working tree | Verified | Secret scan |
| Groq API keys in git history | FOUND | Secret scan (older commits) |
| .env files excluded from Docker | Verified | .dockerignore |

### 4.8 Rate limiting

| Finding | Status | Evidence |
|---|---|---|
| Login rate limiting | Verified | In-process, configurable |
| Password reset rate limiting | Verified | In-process, configurable |
| In-process only (single instance) | Limitation | Redis provisioned but unused |
| No distributed rate limiting | NOT IMPLEMENTED | P1 finding |

### 4.9 Secrets and configuration

| Finding | Status | Evidence |
|---|---|---|
| No secrets in working tree | Verified | Secret scan |
| .env files untracked | Verified | .gitignore |
| .env excluded from Docker context | Verified | .dockerignore |
| Groq keys in git history | FOUND | Secret scan |
| ProductionSafetyGuard enforces non-mock on prod | Verified | ProductionSafetyGuardTest |
| Demo seed guard | Verified | Application config |

### 4.10 Platform administrator protection

| Finding | Status | Evidence |
|---|---|---|
| @PreAuthorize("hasRole('ADMIN')") | Verified | PlatformAdminController |
| Audit logging for admin actions | Verified | AuditService calls |
| No MFA/step-up | NOT IMPLEMENTED | P1 finding |
| Admin endpoints test coverage | Verified | PlatformAdminApiTest |

---

## 5. Recommendations

1. **Rotate Groq API key** and purge from git history before any release.
2. **Remediate npm vulnerabilities** or document accepted risk for build-time deps.
3. **Run backend/AI CVE audit** before production.
4. **Implement MFA** for platform ADMIN before pilot with real data.
5. **Implement Redis-backed rate limiting** or document single-instance constraint.
6. **Add dedicated browser tests** for Phase II admin screens.
7. **Obtain live-provider credentials** for SMS, R2, SMTP, Daraja sandbox verification.

---

*Phase IV security and dependency report — 2026-12-19. Evidence-based. No fabricated results.*
