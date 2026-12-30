# Elekeza Release Checklist

**Date:** 2026-12-19 (Phase III update)
**Repository:** `consolidation/2026-11-19` @ `6247791e8feda831bea3ca77f6cbdfc50d2bb37d`
**Final classification:** DEVELOPMENT NEARLY COMPLETE — SPECIFIC RELEASE BLOCKERS REMAIN

> This document is the authoritative release readiness checklist. It supersedes all prior checklist versions. Historical audit reports remain in the repository as history.

---

## A. Repository and change ownership

- [ ] Branch `consolidation/2026-11-19` at HEAD `6247791e8feda831bea3ca77f6cbdfc50d2bb37d`
- [x] No staged changes at start of Phase III (verified)
- [x] Existing uncommitted changes preserved (pre-existing + Phase II + Phase III)
- [x] Git tags reviewed: `freebuff-snapshot/*`, `safety/pre-pilot-2026-10-13`, `v0.1.0-exhibition-rc1` through `rc4`, `v0.1.0-pilot`, `v0.1.0-pilot-final`, `v0.1.0-pilot-r2`
- [ ] Clean release commit proposed (not yet created)
- [ ] No secrets in working tree (verified; `.env` files untracked and excluded from Docker context)
- [ ] Git history secret scan completed (Groq API keys found in older commits — rotate and purge before release)

## B. Build and regression

- [x] Frontend `tsc --noEmit`: exit 0
- [x] Frontend Vitest: 101/101 passed (14 files)
- [x] Frontend production build: exit 0; 61 static pages; PWA generated
- [x] Backend full suite: 453 tests / 69 classes, 0 failures/errors/skipped
- [x] AI offline suite: 605 passed, 58 deselected, 4 warnings
- [x] AI live smoke: 3 passed (health, simplify, quiz)
- [x] Backend→AI live roundtrip: adapted lesson+quiz, tutor provider/fallback/audit verified
- [x] Live API journey probes: 25/25 passed
- [x] Playwright browser suite: 52/52 passed (9 specs, 17.9 min)
- [x] PostgreSQL staging gate: 23/23 migrations (v23), 0 failed; prod backend health 200; prod frontend `/login` 200; synthetic auth flow passes
- [x] DB restore drill: 62 tables/592 constraints/93 FKs, Flyway 23/23, restored-DB backend health 200
- [ ] Docker build/compose/TLS: **NOT TESTED** (Docker daemon down)

## C. Migration verification (V1–V23)

- [x] 23 migration files present
- [x] V23 schema: sms_deliveries, email_deliveries, ai_usage_records, ai_usage_quotas, payment_reconciliation_events, institutions status/approval, content content_type/file_size
- [x] Migration ordering verified (V1→V23 sequential)
- [x] Foreign keys and indexes verified by staging gate
- [x] Tenant identifiers present
- [x] Entity mappings match schema (Hibernate validate passes)
- [x] Data preservation verified by restore drill
- [ ] Rollback implications documented (forward-only; restore from backup is IC decision)
- [ ] Target PostgreSQL 16+ gate: **NOT VERIFIED** (PG15.17 gate passed)

## D. SMS integration

- [x] AfricaTalkingSmsProvider rewritten: form-encoded, username config, proper API contract, no fabricated IDs, masked logs
- [x] SmsDelivery entity/repo/service/scheduler/DLR controller
- [x] NotificationService passes institution/user/idempotency keys
- [x] Tests: AfricaTalkingSmsProviderTest, SmsDeliveryServiceTest (17), NotificationServiceTest — all pass
- [x] Retry exhaustion, transient failure backoff, idempotency duplicate verified
- [x] DLR callback at `POST /api/sms/delivery-report`
- [ ] Live/sandbox verification: **BLOCKED** (no credentials)

## E. Cloudflare R2 integration

- [x] CloudflareR2Provider: S3 client/presigner, credential management, upload/download/delete, signed URLs, tenant isolation, fail-closed
- [x] LocalDiskStorageProvider for dev
- [x] StorageMaintenanceService orphan scan (dry-run default)
- [x] ContentController tenant-scoped keys, private download, delete
- [x] Tests: CloudflareR2ProviderTest, LocalDiskStorageProviderTest, ContentStorageApiTest, ContentUploadSecurityTest — all pass
- [ ] Live R2 verification: **BLOCKED** (no credentials)

## F. AI usage observability

- [x] AiUsageRecord/AiUsageQuota entities and repos
- [x] RealAiClient usage headers, quota check, classified errors, usage recording
- [x] AiUsageService: record/quota/summary/aggregate/unusual detection
- [x] Admin APIs: `/api/admin/ai-usage`, `/quotas`, `PUT /quotas/{institutionId|global}`
- [x] Middleware in ai-elewa emits response headers
- [x] Pricing from AI_PRICING_JSON; quotas per school or global
- [x] Error classification: PROVIDER_ERROR, RATE_LIMIT, TIMEOUT, FALLBACK
- [x] Tests: 605 AI offline pass (including 2 new test_usage_headers.py)
- [x] Frontend PlatformAdminScreen AI usage tab with KPIs, bar chart, filters, quotas
- [ ] Live-provider token/cost dashboard visualisation: **PARTIAL** (backend APIs exist; frontend wired)
- [ ] Langfuse tracing: **NOT CONFIGURED**

## G. Platform administration

- [x] School approval workflow: status/suspended_reason/approved_at/approved_by (V23), defaults inactive dev/active prod, PENDING_APPROVAL, login blocked until APPROVED, approve/suspend/reactivate APIs
- [x] User administration: search/patch active/revoke sessions via JPA Specification
- [x] AI usage monitoring: platform-admin APIs
- [x] Payment reconciliation queue: MpesaService persists unknown/mismatch events; frontend reconciliation tab
- [x] SMS/email delivery visibility: admin view masks recipient; DLR callback
- [x] Service health: integrations health scan, backup status, orphan storage scan
- [x] Audit trail: comprehensive audit logging
- [x] Frontend PlatformAdminScreen: all tabs wired to backend APIs
- [ ] MFA/step-up for platform ADMIN: **NOT IMPLEMENTED**

## H. Backup and disaster recovery

- [x] backup-database.sh: pg_dump -Fc, sha256, AES-256 encryption, offsite copy, rclone, retention
- [x] restore-database.sh: checksum verify, refuses existing DB, decrypt, restore, verify tables/Flyway
- [x] Self-test: backup→restore drill PASS (62 tables, 592 constraints, 93 FKs, Flyway 23/23, restored-DB health 200)
- [x] Pre-modification workspace backup: `backups/final-20261219-1900/` (6/6 checksums)
- [ ] Automated scheduled backup: **NOT DEPLOYED**
- [ ] PITR/WAL archiving: **NOT CONFIGURED**
- [ ] Named backup owner: **NOT ASSIGNED**

## I. Security review

- [x] npm audit: 15 vulnerabilities (2 low, 11 moderate, 1 high, 1 critical) — documented
- [x] Secret scan: no secrets in working tree; .env files excluded from Docker context
- [x] Git history: Groq API keys found in older commits (rotate + purge before release)
- [x] PII logging fixed: SMS recipient masked
- [x] Tenant isolation verified: multi-tenant tests pass
- [x] RBAC verified: @PreAuthorize enforcement, live probe 25/25
- [x] File access: tenant-scoped keys, path traversal protection
- [x] Rate limiting: login/reset limits (in-process, single-instance)
- [x] Callbacks: DLR callback endpoint, CSRF ignored for DLR
- [x] Audit logging: comprehensive
- [ ] Backend dependency CVE scan: **NOT RUN** (Gradle daemon issues)
- [ ] DAST/SAST/pen test: **NOT PERFORMED**
- [ ] Dockerfile review: **DONE** (non-root, security headers, no secrets)

## J. Docker and runtime

- [x] Dockerfile review: frontend (non-root, API URL required), AI (Tesseract, non-root), backend (PORT)
- [x] docker-compose.yml reviewed: postgres 16, Redis (unused), backend, AI, frontend, nginx, health checks
- [x] render.yaml reviewed
- [ ] Docker build: **NOT TESTED** (daemon down)
- [ ] Docker compose up: **NOT TESTED**
- [ ] Container health checks: **NOT TESTED**
- [ ] TLS/HSTS/secure cookies on real domain: **NOT VERIFIED**

## K. Frontend user journeys

- [x] Learner: dashboard, lessons, quizzes, exams, tutor, progress, assignments
- [x] Teacher: classes, learners, attendance, assignments, exams, grading, reports
- [x] Guardian: wards, progress, attendance, results, fees, communication
- [x] Independent learner: register, onboarding, preferences, tutor
- [x] School admin: onboarding, staff/learner management, finance, curriculum
- [x] Platform admin: overview, institutions, users, AI usage, reconciliation, deliveries, ops, audit, flags, health, waitlist
- [x] Mobile screens: Playwright responsive tests pass
- [x] Empty states: verified in browser suite
- [x] API error handling: verified
- [ ] New Phase II admin screens: browser-tested via existing Playwright suite (52/52); new dedicated tests for changed functionality **RECOMMENDED**

## L. Documentation

- [x] ELEKEZA_MASTER_PRODUCTION_READINESS.md updated (Phase III)
- [x] ELEKEZA_RELEASE_CHECKLIST.md updated (Phase III)
- [x] ELEKEZA_OPERATIONS_RUNBOOK.md updated (Phase III)
- [x] ELEKEZA_EXTERNAL_INTEGRATIONS.md updated (Phase III)
- [x] Architecture diagrams updated (ASCII in master doc)
- [x] V23 reflected
- [x] SMS/R2/AI usage architecture included
- [x] Platform-admin capabilities documented
- [x] Dependency vulnerabilities recorded
- [x] Contradictory old completion statements removed

## M. Final release freeze

- [x] Change inventory prepared (see §N below)
- [ ] No secrets in proposed release (verify)
- [ ] No local databases in proposed release (verify)
- [ ] No unnecessary caches or build outputs (verify)
- [x] Release candidate checklist prepared
- [ ] **No commit, push, tag or deploy performed**

## N. Git change inventory

**Modified files (key):**
- backend/src/main/kotlin/... (32 files: SMS, storage, AI, platform admin, payments, institution, config, content, notification)
- backend/src/test/kotlin/... (12 files: new/modified tests)
- backend/src/main/resources/db/migration/V23__... (1 migration)
- backend/src/main/resources/application.yaml, application-prod.yaml
- frontend/src/features/admin/api.ts, PlatformAdminScreen.tsx
- scripts/backup-database.sh, scripts/restore-database.sh, scripts/backup-cron.example
- scripts/staging-gate.sh (GRADLE_USER_HOME override)
- ai-elewa/ai_client.py, ai-elewa/main.py, ai-elewa/Dockerfile
- .gitignore, render.yaml, infrastructure/nginx/templates/nginx.conf.template

**New files:**
- backend/src/main/kotlin/... (SmsDelivery, LocalDiskStorageProvider, AiUsage, PlatformAdminController, EmailDelivery, PaymentReconciliationEvent, StorageMaintenanceService, etc.)
- backend/src/test/kotlin/... (AfricaTalkingSmsProviderTest, SmsDeliveryServiceTest, LocalDiskStorageProviderTest, CloudflareR2ProviderTest, AiUsageServiceTest, PlatformAdminApiTest, ContentStorageApiTest, etc.)
- ai-elewa/tests/test_usage_headers.py
- release-evidence/phase2-2026-12-19/ (logs, report)
- release-evidence/final-2026-12-19/ (logs, report)

**Deleted files:**
- CHANGELOG.md, DECISIONS.md, backend/HELP.md, backend/README.md, ai-elewa/README.md, ai-elewa/tools/* (pre-existing deletions)

**Staged (from prior phase):**
- docs/audit/2026-12/03_INTEGRATION_REGISTER.md
- docs/audit/2026-12/04_DEFECT_AND_REPAIR_REGISTER.md
- docs/audit/2026-12/05_SECURITY_AND_PRIVACY_AUDIT.md
- docs/audit/2026-12/06_DATABASE_AND_MIGRATION_AUDIT.md

---

## O. Remaining external requirements

See `ELEKEZA_EXTERNAL_INTEGRATIONS.md` and `ELEKEZA_MASTER_PRODUCTION_READINESS.md` §28.

---

## P. Final classification

**DEVELOPMENT NEARLY COMPLETE — SPECIFIC RELEASE BLOCKERS REMAIN**

Blockers: (1) uncommitted tree, (2) live-provider verification (SMS/R2/SMTP/Daraja), (3) target PG16+ gate, (4) Docker build/compose/TLS, (5) data export/legal review, (6) guardian self-registration/payment eligibility, (7) manual accessibility, (8) offsite backup/PITR, (9) monitoring/alerting wiring.

Safe now: controlled internal verification with synthetic data on local/staging path.
