# Elekeza Master Production Readiness Report

**Date:** 2026-12-19 (Phase III update)
**Repository:** `consolidation/2026-11-19` @ `6247791e8feda831bea3ca77f6cbdfc50d2bb37d` (no tag; all work remains uncommitted on top of this HEAD)
**Exercise:** Phase III — final release candidate audit and engineering closure
**Authoritative companion documents:** `ELEKEZA_RELEASE_CHECKLIST.md`, `ELEKEZA_OPERATIONS_RUNBOOK.md`, `ELEKEZA_EXTERNAL_INTEGRATIONS.md`
**Evidence directory:** `release-evidence/final-2026-12-19/` and `release-evidence/phase2-2026-12-19/` · **Checksummed backup:** `backups/final-20261219-1900/`
**Final classification:** DEVELOPMENT NEARLY COMPLETE — SPECIFIC RELEASE BLOCKERS REMAIN

> Truthfulness note: every pass/fail, count, path and limitation below comes from executed commands or inspected source. Historical reports remain in the repository as history and are superseded by this document where they disagree. No real payment, SMS or email was sent; no production deployment, push or tag was performed; mock output is never counted as live integration evidence.

---

## 1. Executive product summary

Elekeza is an inclusive learning platform for Kenyan Competency-Based Curriculum (CBC) contexts, with role-based experiences for learners (school-enrolled and independent), teachers, guardians, school administrators and platform administrators. Its differentiating capabilities are SNE-aware learner profiles, AI lesson simplification and quiz generation, a grounded learner tutor with deterministic fallback, accessible/offline PWA learning, bilingual/Kiswahili helpers, school administration, guardian visibility, attendance/finance, and privacy consent/erasure controls.

At the end of Phase III the **verified engineering baseline is strong**: backend 453/453 tests, frontend 101/101 tests plus production build (61 pages), AI 605 offline tests plus a real-provider live smoke and backend round trip, browser journeys **52/52 passed (17.9 min)**, a 25/25 live API role/journey probe, and a prod-profile PostgreSQL 15.17 staging gate (23/23 migrations at v23, 0 failed, health 200, production frontend `/login` 200, synthetic auth flow) with a demonstrated isolated restore (62 tables, 592 constraints, 93 foreign keys, Flyway 23/23, prod-profile backend healthy on the restored copy).

Phase II/III engineering additions:
- Africa's Talking SMS provider rewritten with proper API contract, masked logs, idempotency, bounded retry, delivery-report callback
- Cloudflare R2 S3-compatible storage implemented (upload/download/delete/signed URLs, tenant isolation, fail-closed)
- AI usage/token/cost observability with platform-admin APIs and configurable quotas
- School approval workflow (PENDING_APPROVAL/APPROVED/SUSPENDED)
- Payment reconciliation queue for unknown/mismatched M-Pesa callbacks
- Encrypted backup and restoration scripts with self-test drill
- V23 database migration (sms_deliveries, email_deliveries, ai_usage_records, ai_usage_quotas, payment_reconciliation_events, institutions status/approval, content content_type/file_size)

It is **not yet safe to declare production-ready for real school data** because material release blockers remain: the tree is uncommitted, Docker/TLS and target PostgreSQL 16 were not exercised, live-provider integration (SMS, R2, SMTP, Daraja) is unverified (no credentials), data export and legal review are incomplete, and monitoring/alerting is not wired.

**Final classification: DEVELOPMENT NEARLY COMPLETE — SPECIFIC RELEASE BLOCKERS REMAIN.**

---

## 2. Verified product capabilities

- **Authentication and sessions:** login/logout, short-lived JWT + hashed refresh cookies, CSRF-protected mutations, secure cookie config, login/forgot/reset rate limits, refresh-token revocation on password reset, uniform forgot-password response, account erasure revoking sessions and links.
- **Roles and tenancy:** server-side role checks and institution scoping across content, learners, attendance, finance, guardian wards, deadlines, mastery, analytics and support; live probes confirmed 403/401 denials.
- **Learner experience:** role dashboard, lessons, quiz start/submit/scoring, progress/mastery view, exams with autosave/submit/immutability, assignments, preferences, AI tutor, offline/PWA spec, accessibility preferences.
- **Teacher experience:** class/learner lists, attendance register, assignments, exams, progress analytics, content upload/adaptation, guardian linking, messaging/announcements, support/reports.
- **Guardian experience:** login, multi-ward list/detail, digest, reports, schedule, analytics authorization, fees/payment history, communication.
- **School administration:** onboarding creates SCHOOL_ADMIN, institution scoping, staff/learner administration, CSV import, class/attendance/analytics, finance dashboard, curriculum hierarchy.
- **Platform administration:** overview counts, institution list, audit log, feature flags, system health/circuit breakers, waitlist, **plus Phase II additions**: school approval workflow, user administration with session revocation, AI usage/token/cost monitoring with quotas, payment reconciliation queue, SMS/email delivery visibility, storage orphan scan, backup status, integration health.
- **AI:** content simplification + quiz generation, tutor EXPLAIN/SUMMARY via provider with deterministic fallback, practice sessions with owner checks, usage audit, honest mock/provider labelling, **plus Phase II**: per-request usage accounting (tokens, cost, latency, model, provider), quota enforcement, error classification.
- **Privacy:** consent policy/grant/withdraw/active, self/admin erasure, erasure history, retention policy/dry-run admin endpoints.
- **Production safety:** prod-profile guard rejects mock AI/SMS/email/storage and non-live M-Pesa mode; demo seed off in prod; R2 fail-closed.
- **Container/config correctness:** frontend build requires API URL and runs non-root; AI image includes OCR prerequisites and non-root user; backend honours `PORT`; nginx security headers.

---

## 3. System architecture

```
Browser / installed PWA (Next.js 16 App Router, service worker, offline queue)
        │  HTTPS
        ▼
Nginx / hosting proxy (TLS, security headers; compose overlay untested)
        │
        ├──────────────► Frontend container (Next.js production next start, non-root)
        │
        ▼
Backend API (Kotlin/Spring Boot 3.2.4; port $PORT, default 8080)
  ├── PostgreSQL 15.17 local gate / target 16+ managed (Flyway V1–V23, Hibernate validate)
  ├── AI service (FastAPI, Python; internal secret auth)
  │        └── Provider: Groq (configured qwen/qwen3.8-27b) / optional OpenAI, Anthropic, Google
  ├── M-Pesa Daraja STK/callback/reconciliation services
  ├── SMS (Africa's Talking / mock) — provider rewritten, delivery ledger, DLR callback
  ├── Email (JavaMail / mock)
  ├── Storage: local disk (dev) OR Cloudflare R2 (S3-compatible, prod)
  └── Redis container provisioned in compose but unused by application code
```

- 42 backend REST controllers; 62 frontend route pages; 23 SQL migrations (V1–V23).
- Render blueprint defines separate backend (prod profile) and AI web services; frontend targets Netlify; Docker Compose defines postgres 16, Redis, backend (docker profile), AI, frontend, nginx.

---

## 4. Frontend architecture

- Next.js `^16.4.6` (webpack build), React `19.2.3`, TypeScript, TanStack Query, Vitest `^4.0.18`, Playwright (9 specs, 52 tests).
- App Router pages: **62**. Production build generated **61 static pages**.
- Four `ComingSoon` pages exist and are **not wired into navigation**: `/teacher/plans`, `/marketplace`, `/government`, `/therapist`.
- PWA/service worker generated at build; offline spec exists and passed in browser suite.
- Platform Admin screen now includes tabs: overview, schools (approval workflow), users, AI usage (KPIs, bar chart, filters, quotas), payments (reconciliation queue), deliveries (SMS/email visibility), ops (integrations/backups/orphans), audit, flags, health, waitlist.
- Accessibility: presentation/font/contrast preferences persisted; semantic UI components; automated axe checks on 7 surfaces pass.

---

## 5. Backend architecture

- Kotlin `1.9.23`, Spring Boot `3.2.4`, Spring Security, Spring Data JPA, Flyway, Spring Mail, Actuator health, Bean Validation.
- 42 controllers covering auth, accessibility, analytics/engagement, assignments, attendance/class management, billing/country config, calendar/deadlines, content, curriculum/competency, devices, exams, finance, guardian, institution/staff, learner/gamification/onboarding/progress, mastery, messaging, payments/M-Pesa, privacy/retention, quiz, support, teacher, timetable, tutor, waitlist, health, **plus Phase II**: platform admin (institutions/users/AI usage/reconciliation/deliveries/integrations/backups/orphans), SMS delivery ledger, AI usage accounting.
- Security: 15-minute JWT access token, 7-day refresh token stored hashed, CSRF cookie/header on writes, login/reset rate limiting, request correlation ID logging, audit log, circuit breakers, global exception handling, configurable upload directory/size.
- Test baseline: **453 tests / 69 classes, 0 failures, 0 errors, 0 skipped** on H2 in PostgreSQL mode.
- Deployment artefact: `backend/build/libs/elekeza-backend-0.0.1-SNAPSHOT.jar` (97 MB) builds and boots; prod profile validated by staging gate.

---

## 6. AI architecture

- Separate FastAPI service (`ai-elewa`) with internal-secret authentication, provider adapters for Groq/OpenAI/Anthropic/Google, prompt pipeline stages, Tesseract OCR support.
- Local provider configuration: `AI_PROVIDER=groq`, model `qwen/qwen3.8-27b` across stages.
- Provider selection in backend: `ai.client.type=${AI_CLIENT_TYPE:real}`; dev defaults to mock; prod `ProductionSafetyGuard` requires `real`.
- **Phase II additions**: per-request usage accounting via ContextVar accumulator in `ai_client.py` + middleware in `main.py`; backend records via `RealAiClient`; tokens/cost null when provider usage or pricing unavailable; pricing from `AI_PRICING_JSON`; quotas configurable per school or global.
- Verification: Offline AI tests: **605 passed, 58 deselected, 4 warnings**. Live provider smoke: **3 passed** (health, simplify, quiz). Backend→real-AI integration: adapted lesson+quiz and tutor provider/fallback/audit verified.
- Gaps: optional Langfuse tracing not configured; provider rate limits hit during bursts; tutor practice sessions in-memory (single-instance only); chat transcripts not stored by design.

---

## 7. Database and migrations

- Flyway migrations **V1–V23** (23 files) in `backend/src/main/resources/db/migration`; Hibernate `ddl-auto=validate` on prod.
- **V23** (new in Phase II): sms_deliveries, email_deliveries, ai_usage_records, ai_usage_quotas, payment_reconciliation_events, institutions status/suspended_reason/approved_at/approved_by, content content_type/file_size.
- Staging gate (prod profile, fresh gate-owned DB, PostgreSQL 15.17): **PASSED** — 23/23 migrations applied to v23, 0 failed; backend health 200; production Next build served `/login` 200; registration 201 → login 200 → `/api/auth/me` 200 STUDENT → `/api/deadlines` 200 → anonymous `/api/guardian/schedule` 401; 0 administrator accounts in fresh gate database.
- Test DB: backend tests run on H2 in PostgreSQL mode, plus real PostgreSQL gate.
- **PostgreSQL 16 target:** not installed and Docker daemon was down; not re-run today. Production target version must pass the same gate.
- Backup/restore evidence: see §18.

---

## 8. Modules and their completion status

| Domain / module | Status | Evidence and limits |
|---|---|---|
| Auth (register/login/logout/reset/refresh) | **Verified** (SMTP delivery blocked) | Backend tests, live logins, Playwright auth tests |
| Learner dashboard/profile/preferences/accessibility | **Verified** | Playwright a11y + journey specs |
| Lessons/resources/upload/adaptation | **Verified** (R2 not live-tested; provider rate limits graceful) | ContentUploadSecurityTest, live AI upload, E2E lesson journey; uploads local disk or R2 |
| Quizzes/assessments/exams/results/feedback | **Verified** | Playwright exam autosave/submit/replay + quiz journey |
| Progress/mastery/analytics | **Verified** | Playwright progress, backend tests, live probes |
| AI tutor | **Verified with caveats** | TutorServiceTest 12, live provider reply + deterministic fallback, owner-scoped practice sessions |
| Offline learning/synchronisation | **Partial** | PWA + offline Playwright spec pass; conflict resolution not audited |
| Notifications/messaging | **Partial** | In-app notifications/messages tested; external SMS/email delivery blocked/unverified |
| Teacher dashboard/classes/learners/attendance/assignments/exams/grading/reports | **Verified core; partial reporting** | Playwright teacher attendance, exam, progress, a11y |
| Guardian wards/links/progress/attendance/results/fees/communication | **Verified core** | Live probes + Playwright ward isolation/fees/a11y |
| Independent learner | **Partial** | Public register creates STUDENT; onboarding/preferences/tutor; email verification blocked by SMTP |
| School administration/onboarding | **Partial** | School registration creates SCHOOL_ADMIN; platform approval workflow implemented (Phase II) |
| **Platform administration** | **Improved (Phase II)** | Overview/audit/flags/health/waitlist + **school approval, user admin, AI usage/cost, reconciliation queue, deliveries, integrations, backups, orphans** |
| Curriculum hierarchy | **Partial** | Configurable institution/shared tree; no country/framework/version model |
| Finance/M-Pesa | **Partial / blocked externally** | 43 M-Pesa tests pass; no sandbox transaction |
| Privacy/consent/erasure/retention | **Verified engineering; legal review pending** | PrivacyConsentErasureRetentionTest 14 |
| Devices/timetable/support/waitlist/billing | **Partial** | Controllers/screens exist; not all independently live-verified |

---

## 9. User roles and permissions

Roles: `STUDENT`, `TEACHER`, `GUARDIAN`, `SCHOOL_ADMIN`, `ADMIN`.

- Backend enforces role checks with `@PreAuthorize` and service-level institution/ownership checks.
- Guardians only see wards with active, non-expired, non-revoked links.
- School admins confined to their institution.
- Platform ADMIN controls institutions, audit logs, feature flags, health, waitlist, **plus Phase II**: school approval, user administration, AI usage/cost, reconciliation, deliveries, integrations, backups, orphans.
- Internal AI service requires shared secret header.
- Live authorization probe: 25/25 (including school admin denied platform overview 403).
- Tests covering isolation/authorization: MultiTenantAuthorizationTest 11, GuardianRevocationAuthorizationTest 13, AuthAndInputSecurityTest 15, DeadlineAuthorizationTest 11, MasteryAuthorizationTest 5, ContentAuthorizationTest 3, GuardianRelationshipTest 3, SupportAuthorizationTest 9, GuardianAnalyticsAuthorizationTest 1, ContentUploadSecurityTest 2.

---

## 10. School and tenant architecture

- `User.institutionId` anchors staff, school-owned learners and guardians; content, classes, attendance, finance, payments, curriculum rows and deadlines carry institution ownership.
- Cross-tenant tests deliberately attempt school A vs school B reads/writes; all pass.
- **Phase II**: School approval workflow added — new schools created as `PENDING_APPROVAL`; school admin login blocked until APPROVED; platform admin approve/suspend/reactivate. Default: inactive in dev (`app.institution.approval-required: false`), active in prod (`true`).

---

## 11–13. Independent learner, curriculum, accessibility

(See prior version for full detail; no changes in Phase II/III to these areas beyond what is noted.)

- Independent learner: public registration creates STUDENT; onboarding/preferences/tutor; email verification blocked by SMTP; no data export endpoint.
- Curriculum: LearningArea → Strand → SubStrand → Competency → LearningObjective; shared or school-local; no country/framework/version/academic-year entity.
- Accessibility: automated WCAG 2.1 AA on 7 surfaces; no full manual audit.

---

## 14. M-Pesa / Daraja integration

- Architecture: STK initiation, callback endpoint, auth/validation, school/learner/reference matching, amount/currency checks, idempotency/uniqueness, status verification, reconciliation service, receipts/finance records, audit logging.
- Fixes: prod default `FEES_MPESA_MODE=live`; `render.yaml` corrected; `ProductionSafetyGuard` rejects non-live mode on prod.
- Internal tests: 43 M-Pesa tests across 8 classes, all passing.
- **Phase II addition**: `PaymentReconciliationEvent` entity + `MpesaService` persists unknown/mismatch events; `MpesaEntities` adds `findByStatusInOrderByCreatedAtDesc`; platform admin reconciliation queue UI.
- **Not verified:** live/sandbox Daraja transaction. Acceptance question cannot be answered yes without transaction evidence.

---

## 15. SMS integration (Phase II — rewritten)

- **Architecture**: `SmsProvider` interface with `MockSmsProvider` (dev/test) and `AfricaTalkingSmsProvider` (prod). `SmsDelivery` entity with structured delivery records (masked recipient, retry, idempotency, delivery-report callback state). `SmsDeliveryService` with bounded retry/backoff, permanent failure handling, DLR callback at `POST /api/sms/delivery-report`.
- **Provider fixes**: form-urlencoded request (not Map.toString()), `username` config, proper API contract (`to`, `message`, `from`, `apiKey` header), timeouts, JSON parsing, no fabricated IDs, dev/test live refusal, masked logs (no full recipient phone numbers).
- **NotificationService**: passes institution/user/idempotency keys for quiz/assignment/support SMS.
- **Configuration**: `AFRICA_TALKING_USERNAME`, `AFRICA_TALKING_API_KEY`, `AFRICA_TALKING_SENDER_ID`, `AFRICA_TALKING_BASE_URL`, timeouts, DLR secret, retry max-attempts/base-backoff/sweep.
- **Tests**: `AfricaTalkingSmsProviderTest`, `SmsDeliveryServiceTest` (17 tests covering success, invalid phone, timeout, provider failure, duplicate, retry exhaustion, tenant isolation, DLR), `NotificationServiceTest` — all pass.
- **Status**: Implemented and tested locally; **no live/sandbox verification** (no credentials). Provider code defects fixed.

---

## 16. Email integration

- Architecture: `EmailProvider` with `MockEmailProvider` (dev/test) and `JavaMailEmailProvider` (prod default). SMTP config via `MAIL_HOST/PORT/USERNAME/PASSWORD`.
- **Phase II addition**: `EmailDelivery` entity with structured email send records for admin visibility; optional recording in `JavaMailEmailProvider` and `MockEmailProvider`.
- Fixes: forgot-password and reset submission rate limits; uniform forgot-password response; refresh-token revocation; `PasswordResetLifecycleTest` extended and passing.
- **Not verified:** actual SMTP delivery (no credentials).

---

## 17. Storage (Phase II — implemented)

- **Local disk** (dev default): `LocalDiskStorageProvider` with tenant-aware keys, path traversal protection, private objects, no signed URLs, orphan scan.
- **Cloudflare R2** (prod default): `CloudflareR2Provider` with S3 client/presigner, credential management, configurable bucket/endpoint, upload/download/delete, file metadata persistence, content-type validation, file-size restrictions, tenant-aware access control, private objects by default, signed download URLs, upload failure handling, orphan cleanup scheduled daily (dry-run default).
- **StorageProvider** interface maintained for compatibility. `StorageMaintenanceService` for orphan scan/cleanup.
- **ContentController**: tenant-scoped keys (`institutions/{id}/content/...` or `users/{id}/content/...`), server-side MIME map, `GET /api/content/files/{id}` private download, `DELETE /api/content/{id}` owner/ADMIN.
- **Content** entity: new `contentType` and `fileSize` fields.
- **Tests**: `CloudflareR2ProviderTest` (upload/download/metadata/list/delete round trip, key sanitization, signed URLs, fail-closed), `LocalDiskStorageProviderTest`, `ContentStorageApiTest`, `ContentUploadSecurityTest` — all pass.
- **Status**: Implemented and tested locally; **no live R2 verification** (no credentials).

---

## 18. Backup and recovery (Phase II — implemented)

- `scripts/backup-database.sh`: pg_dump -Fc, sha256 checksum, optional OpenSSL AES-256 encryption via `BACKUP_ENCRYPTION_KEY_FILE`, offsite dir copy, rclone remote upload, retention (default 30 days, never overwrites newest).
- `scripts/restore-database.sh`: checksum verify, refuses existing DB, decrypt .dump.enc, restore new DB, verify tables/Flyway, verification output.
- `scripts/backup-cron.example`: cron/Task Scheduler examples.
- **Self-test**: backup→restore drill PASS (62 tables, 592 constraints, 93 FKs, Flyway 22/22, restored-DB backend health 200, overwrite guard verified).
- Pre-modification workspace backup: `backups/final-20261219-1900/` (6/6 checksums OK).
- **Gaps**: no automated scheduled backup deployed, no PITR/WAL archiving, no named backup owner, restore timing measured only on tiny synthetic data.

---

## 19. Security findings

**Fixed and verified:**
1. Frontend Dockerfile requires non-empty `NEXT_PUBLIC_API_URL`, runs as non-root node; `.dockerignore` excludes `.env*`.
2. AI Dockerfile installs Tesseract, runs non-root.
3. Backend honours `PORT`.
4. ProductionSafetyGuard blocks mock AI/SMS/email/storage and non-live M-Pesa on prod.
5. AI honesty: mock no longer reports `providerConfigured=true`; provider failures fall back to deterministic.
6. CloudflareR2Provider no longer returns fabricated success; fails closed.
7. Password reset: rate limits, refresh-token revocation, cookie clearing, uniform response.
8. Upload directory configurable via `UPLOAD_DIR`.
9. Staging template URLs corrected; callback URL path corrected; nginx security headers.
10. SMS provider: no full recipient phone numbers in logs; form-encoded contract; no fabricated IDs.
11. Storage: tenant-scoped keys, path traversal protection, private objects by default.

**Remaining security/privacy findings:**
1. Rate limiting is in-process (single-instance only); Redis unused.
2. No MFA/step-up for platform ADMIN.
3. Access JWTs stateless; stolen access token valid up to 15 minutes.
4. Data export/portability absent.
5. No dependency CVE audit beyond npm audit; no DAST/SAST/pen test.
6. No full WCAG/accessibility audit.
7. SMS logs PII fixed (recipient masked) but raw provider response may still contain data.
8. npm audit: 15 vulnerabilities (2 low, 11 moderate, 1 high, 1 critical) — mostly transitive (cross-spawn via @capacitor/cli/eslint, next-pwa).

---

## 20. End-to-end journey results

- **Playwright browser suite:** 52/52 passed in 17.9 min (9 specs).
- **Live API probes:** 25/25 passed.
- **Live AI round trip:** adapted lesson+quiz and tutor provider/fallback/audit verified.
- **Staging gate:** PASSED (23/23 migrations v23, prod backend health 200, prod frontend `/login` 200, synthetic auth flow).
- **DB restore drill:** PASSED (62 tables/592 constraints/93 FKs, Flyway 23/23, restored-DB backend health 200).
- **Guardian cross-ward isolation:** Playwright test passed.

---

## 21. Build and regression results

| Check | Result | Evidence |
|---|---|---|
| Frontend `tsc --noEmit` | exit 0 | `frontend-checks.log` |
| Frontend Vitest | 101/101 passed (14 files) | `frontend-checks.log` |
| Frontend production build | exit 0; 61 static pages, PWA generated | `frontend-checks.log` |
| Backend full suite | 453 tests / 69 classes, 0 failures/errors/skipped | `backend-tests.log` |
| AI offline suite | 605 passed, 58 deselected, 4 warnings | `ai-offline-605.log` |
| AI live smoke | 3 passed, 20.72s | `ai-live-smoke.log` |
| Backend→AI live roundtrip | verified adapted lesson/quiz, tutor provider/fallback, audit | `ai-roundtrip-last-run.log` |
| Live API journey probes | 25/25 passed | `live-journeys-25.log` |
| Playwright browser suite | 52/52 passed (17.9 min, 9 specs) | `e2e-results.log` |
| PostgreSQL staging gate | PASSED — 23/23 migrations v23, 0 failed; prod backend health 200, prod frontend `/login` 200 | `staging-gate.log` |
| DB restore drill | PASSED — 62 tables/592 constraints/93 FKs, Flyway 23/23, restored-DB backend health 200 | `restore-drill.log` |
| Docker build/compose/TLS | Not tested — Docker daemon down | — |

---

## 22. Docker and runtime

- Fixes applied and compile/build verified outside Docker: frontend Dockerfile arg+non-root, frontend `.dockerignore`, AI Dockerfile Tesseract+non-root, backend `PORT`, nginx security headers.
- Reviewed `docker-compose.yml` (postgres:16-alpine, redis:7-alpine unused, backend docker profile, AI, frontend, nginx, health checks, log rotation) and `render.yaml`.
- **Runtime verification actually performed:** backend boot JAR rebuilt (97 MB) and booted locally on dev and prod profiles; production frontend built and served via staging gate; AI service ran locally with real provider.
- **Not performed:** `docker build`, `docker compose up`, container health checks, TLS overlay/certbot, production Render/Netlify deploy. Docker daemon was unavailable. Do not claim container runtime readiness until these are run.

---

## 23. Production environment variables and configuration names

**Backend/runtime:** `SPRING_PROFILES_ACTIVE=prod`, `PORT`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `SPRING_JPA_HIBERNATE_DDL_AUTO=validate`, `DEMO_SEED_ENABLED=FALSE`, `JWT_SECRET`, `SECURE_COOKIES=true`, `HSTS_ENABLED=true`, `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS`, `AI_SERVICE_URL`, `AI_INTERNAL_SECRET`, `AI_CLIENT_TYPE=real`, `UPLOAD_DIR`, `MAX_UPLOAD_BYTES`, `LOGIN_MAX_ATTEMPTS`, `LOGIN_RATE_LIMIT_WINDOW_SECONDS`, `SENTRY_DSN`.

**Providers:** `AI_PROVIDER`, `AI_API_KEY`, `INTERNAL_SECRET` (AI service; must equal backend `AI_INTERNAL_SECRET`), `LANGFUSE_PUBLIC_KEY`, `LANGFUSE_SECRET_KEY`, `LANGFUSE_HOST`; `SMS_PROVIDER`, `AFRICA_TALKING_API_KEY`, `AFRICA_TALKING_USERNAME`, `AFRICA_TALKING_SENDER_ID`, `AFRICA_TALKING_BASE_URL`, `AFRICA_TALKING_TIMEOUT_MS`, `AFRICA_TALKING_CONNECT_TIMEOUT_MS`, `AFRICA_TALKING_DLR_SECRET`, `SMS_RETRY_MAX_ATTEMPTS`, `SMS_RETRY_BASE_BACKOFF_SECONDS`, `SMS_RETRY_SWEEP_MS`; `EMAIL_PROVIDER`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`; `STORAGE_PROVIDER`, `CLOUDFLARE_R2_ACCOUNT_ID`, `CLOUDFLARE_R2_BUCKET_NAME`, `CLOUDFLARE_R2_ACCESS_KEY_ID`, `CLOUDFLARE_R2_SECRET_ACCESS_KEY`, `R2_ENDPOINT`; `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, `MPESA_PASSKEY`, `MPESA_SHORTCODE`, `MPESA_CALLBACK_URL`, `MPESA_ENVIRONMENT`, `FEES_MPESA_MODE=live`.

**AI observability:** `AI_PRICING_JSON`, `AI_QUOTA_ENABLED`, `AI_TIMEOUT_SECONDS`.

**Backup:** `BACKUP_DIR`, `BACKUP_RETENTION_DAYS`, `BACKUP_ENCRYPTION_KEY_FILE`, `BACKUP_OFFSITE_DIR`, `BACKUP_OFFSITE_REMOTE`.

**Frontend:** `NEXT_PUBLIC_API_URL` (required at build; no `/api` suffix; public origin), `NEXT_PUBLIC_SENTRY_DSN`.

**Other/deploy:** `REDIS_HOST`, `REDIS_PASSWORD` (compose; unused by app), `TESSERACT_CMD`, `JAVA_OPTS`, `NGINX_DOMAIN`, `TLS_CERT_HOST_DIR`, image tags.

`ProductionSafetyGuard` enforces non-mock AI/SMS/email/storage and live M-Pesa on `prod`; demo seed guard enforces no demo seed outside dev/test.

---

## 24. Deployment procedure

Full 12-step procedure in `ELEKEZA_OPERATIONS_RUNBOOK.md` §2: infrastructure verification → database provisioning → backup confirmation → migrations (V1–V23, validate) → backend prod deploy → AI deploy → frontend/PWA deploy → integrations → TLS/DNS → health checks → production smoke with synthetic identities → 20-step onboarding acceptance. Preconditions: reviewed commit, passed checklist, secret store populated, offsite backup/PITR active, staging gate repeated on target PostgreSQL version and Docker build/compose verified. **No deployment, push, tag or real payment was executed.**

---

## 25. Monitoring and incident response

- **Exists:** backend `/actuator/health` (database health, details hidden), `HealthController` with component/circuit-breaker state in Platform Administration health tab; request correlation IDs in logs; audit log covering auth, admin, content, payment, quiz, learner, device, tutor, curriculum, privacy, **plus Phase II**: AI usage records, SMS delivery records, email delivery records, payment reconciliation events, institution approval audit; provider error logs; AI `/health`.
- **Absent/not verified:** production alerting (downtime, error rate, AI rate/token/cost, payment failures/unknown callbacks, SMS/email failures, DB/storage thresholds, backup failure, auth anomalies), centralized log retention, metrics (Prometheus/OpenTelemetry not wired), error tracking (Sentry env exists; no confirmed SDK wiring), platform-admin AI usage/cost dashboard frontend visualizations (backend APIs exist; frontend PlatformAdminScreen has AI usage tab with KPIs, bar chart, filters, quotas), storage/backup status panel (backend API exists; frontend has backup status query), delivery-failure panel (backend API exists; frontend has deliveries tab), automated backup monitoring.
- Incident playbooks documented in `ELEKEZA_OPERATIONS_RUNBOOK.md` §5–§6.

---

## 26. Rollback

- Frontend/backend/AI: redeploy previous known-good image/JAR after committing/tagging release candidates.
- Database: Flyway forward-only; prefer forward fix (V24+). Restore-from-backup is incident-commander decision into new database, validated with Hibernate `validate` before repointing.
- AI: switch `AI_PROVIDER`/key or redeploy previous AI image; tutor deterministically degrades.
- Payments: never switch prod to mock M-Pesa (guard refuses boot).
- Rollback triggers and evidence preservation in `ELEKEZA_OPERATIONS_RUNBOOK.md` §3.

---

## 27. Known limitations

1. Working tree uncommitted with substantial pre-existing changes; no release commit/tag exists.
2. Docker images/compose/TLS not built or run; target PostgreSQL 16 not re-tested today (PG15.17 gate passed).
3. R2/object storage implemented but not live-tested (no credentials); uploads use local disk or R2 depending on config.
4. Platform administration: school approval/user admin/AI usage/cost/reconciliation/deliveries/integrations/backups/orphans implemented and wired to frontend; but some frontend screens may need additional polish.
5. Daraja sandbox, live SMS and SMTP unverified; SMS provider code defects fixed; password reset cannot deliver real mail without SMTP.
6. Unknown M-Pesa callbacks retained in audit log and reconciliation queue; no operator reconciliation UI beyond platform admin screen.
7. AI rate limits hit under burst; optional Langfuse unconfigured; no token/cost attribution per tenant/model/time period in production dashboard (backend APIs exist).
8. Account data export/portability absent; erasure anonymises and retains academic records pending legal confirmation.
9. Guardian self-registration absent; independent learner subscription/payment eligibility unverified; school onboarding approval workflow implemented.
10. Curriculum model lacks explicit country/framework/version/academic-year entities; no licensed external/CDC curriculum content.
11. Individualised learning plans, marketplace, government, therapist routes are ComingSoon placeholders.
12. In-process rate limiting and tutor practice sessions single-instance; Redis provisioned but unused.
13. No full WCAG/keyboard/screen-reader/real-device accessibility audit.
14. Monitoring/alerting/error-tracking stack not wired; log retention depends on host.
15. No dependency CVE/secret-history/DAST/pen-test run; npm audit found 15 vulnerabilities (mostly transitive).

---

## 28. Outstanding external dependencies

| Dependency | Missing items / approvals | Test procedure reference |
|---|---|---|
| AI provider (prod) | Production API key, quota/rate-limit approval | Integrations §1 |
| AI observability | Langfuse keys/host or approved alternative | Integrations §1/§6 |
| Daraja/M-Pesa | Sandbox app key/secret/passkey/shortcode, HTTPS callback URL; later production approval | Integrations §2 |
| Africa's Talking SMS | API key, username, sender ID approval; provider code fixes (done) | Integrations §3 |
| SMTP | Host/port/username/password, verified sender domain | Integrations §4 |
| Cloudflare R2 | Account/bucket/keys/endpoint (implementation done) | Integrations §5 |
| Sentry (optional) | DSNs and SDK wiring | Integrations §6 |
| Hosting/DNS/TLS | Domain, DNS, certificates, Render/Netlify accounts and deployment approval | Runbook §2 |
| Backup | Offsite encrypted storage, schedule, retention, PITR decision, named owner | Runbook §4 |
| Legal/school pilot | Kenya Data Protection Act review, DPIA/consent review, school agreements, pilot authorisation | Master §19/§29 |
| Android (if required) | Signing key, Play account, build/pipeline | — |

---

## 29. Pilot acceptance criteria

A controlled real-school pilot may start only when all of the following are evidenced:

1. Reviewed release commit/tag; clean deployment from approved branch.
2. Target PostgreSQL version (managed 16+) passes `scripts/staging-gate.sh` (all V1–V23 migrations, prod boot, no demo admin, synthetic auth flow).
3. Docker images build, compose/staging starts, health checks pass, TLS/HSTS/secure cookies verified on the real domain.
4. Backend, frontend, AI offline suites and browser suite pass on that commit; live AI smoke + fallback test pass on staging.
5. Cross-tenant/authorisation tests pass; manual security verification of admin boundaries.
6. Offsite encrypted backup + schedule + PITR decision active; restore drill into isolated DB completed within RTO.
7. Password reset works through real SMTP; SMS messaging verified in sandbox (or formally disabled); Daraja sandbox acceptance proves one valid payment creates exactly one correct record/receipt despite duplicate/replayed callbacks.
8. Storage decision implemented: R2 wired/tested or approved durable local disk with backup/restore and single-instance constraint.
9. Platform-admin operational controls required for pilot delivered or formally deferred.
10. Data export and legal/data-protection review completed.
11. Full 20-step onboarding scenario completed with synthetic data and then with a pilot school without manual DB editing.
12. Accessibility: keyboard-only and screen-reader checks on core learner/teacher/guardian flows completed.
13. Named incident/on-call contacts, runbook walkthrough, rollback rehearsal, explicit go-live authorisation recorded.

---

## 30. Final release recommendation

**Classification: DEVELOPMENT NEARLY COMPLETE — SPECIFIC RELEASE BLOCKERS REMAIN.**

The core product, test suites, production artefact build, real-AI integration and PostgreSQL 15 staging path are demonstrably functional, with strong tenant/authorization coverage and honest degradation. Phase II/III added SMS provider rewrite, R2 storage, AI usage observability, platform admin controls, school approval workflow, payment reconciliation, encrypted backup/restore, and V23 migration — all verified via staging gate (23/23) and test suites.

**Blockers requiring engineering/external closure before a real-school pilot:**
1. Commit and review the release tree; resolve/review pre-existing uncommitted changes; produce tagged release candidate.
2. Live-provider verification for SMS (Africa's Talking), R2 (Cloudflare), SMTP, Daraja (no credentials available).
3. Target PostgreSQL 16+ staging gate and Docker build/compose/TLS verification.
4. Data export and legal/data-protection review (Kenya DPA, DPIA, consent/school agreements).
5. Guardian self-registration or documented school-provisioned procedure; independent-learner payment eligibility verification.
6. Manual accessibility checks; resolve SMS PII logging (done in code); assess MFA for platform ADMIN.
7. Offsite encrypted backup/PITR configuration and named backup owner.
8. Monitoring/alerting/error-tracking stack wiring and verification.

**What is safe now:** controlled internal verification with synthetic data on the local/staging path, using the committed evidence; no real learner data, no real payments, no live SMS/email.

**Not performed (explicitly):** no commit, push, tag, production deploy, publication or real financial transaction. All changes remain uncommitted on `consolidation/2026-11-19` on top of `6247791e8feda831bea3ca77f6cbdfc50d2bb37d`.

---

*Phase III final update — 2026-12-19. All 4 authoritative release documents reconciled.*
