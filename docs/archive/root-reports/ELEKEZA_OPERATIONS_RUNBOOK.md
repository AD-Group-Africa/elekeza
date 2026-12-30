# Elekeza Operations Runbook

**Date:** 2026-12-19 (Phase III update)
**Repository:** `consolidation/2026-11-19` @ `6247791e8feda831bea3ca77f6cbdfc50d2bb37d`
**Final classification:** DEVELOPMENT NEARLY COMPLETE — SPECIFIC RELEASE BLOCKERS REMAIN

> This document is the authoritative operations runbook. It supersedes all prior versions. Historical audit reports remain in the repository as history.

---

## 1. Pre-deployment checklist

1. Review commit/tag on `consolidation/2026-11-19`; no uncommitted changes except the approved release candidate.
2. Ensure PostgreSQL target version (16+ managed) is running; migration gate passes 23/23 with Hibernate `validate`.
3. Ensure `BACKUP_DIR` exists and is writable; `BACKUP_RETENTION_DAYS` configured; `BACKUP_ENCRYPTION_KEY_FILE` present if encryption enabled.
4. Confirm production environment variables: `SPRING_PROFILES_ACTIVE=prod`, `PORT`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `AI_INTERNAL_SECRET`, `AI_CLIENT_TYPE=real`, `FEES_MPESA_MODE=live`.
5. `ProductionSafetyGuard` must enforce non-mock AI/SMS/email/storage and live M-Pesa on `prod`; demo seed guard enforces no demo seed outside dev/test.
6. Verify release checklist (`ELEKEZA_RELEASE_CHECKLIST.md`) status before each step.
7. Run `scripts/staging-gate.sh --keep-db` on a fresh gate-owned database; verify 23/23 migrations, prod health 200, synthetic auth flow.
8. Capture backup of `backups/` tree if any modification is about to occur.

---

## 2. Database provisioning and migration

### 2.1 Fresh database

- Create new PostgreSQL database owned by the application user.
- Run all migrations `V1__...` through `V23__` sequentially using Flyway.
- Verify Flyway status: 23/23 applied, 0 failed.
- Run `ddl-auto=validate` and ensure no mismatches.
- **Do not** use `ddl-auto=update`.

### 2.2 Migration gate

- Execute `bash scripts/staging-gate.sh --keep-db`
- Confirm: 23/23 migrations applied, 0 failed, backend health 200, production Next `/login` 200, synthetic auth flow passes, no demo administrator accounts.
- If using --keep-db: gate database kept; otherwise teardown and drop gate-owned DB.
- **Do not** reset the original production database.

### 2.3 Migration rollback

- Flyway forward-only. If a migration introduces a regression, a fix migration (e.g., V24__) must be created and applied.
- Restore-from-backup is an incident-commander decision into a new database, validated with `validate` before repointing.
- **Never** reset or rewind the production database.

---

## 3. AI service

### 3.1 Startup

- Ensure AI internal secret matches `AI_INTERNAL_SECRET` (backend) and the FastAPI internal secret header.
- Verify `AI_PROVIDER`, `AI_API_KEY`, model and quota env vars.
- The AI service must be reachable at `AI_SERVICE_URL` (default localhost:8000).
- On `prod`, `ProductionSafetyGuard` rejects mock AI, non-real provider and non-live M-Pesa; boot aborts if violated.

### 3.2 Live provider smoke test

- Call `/api/health` on the AI service.
- Call `/api/simplify` and `/api/quiz` with a test payload; provider reply and deterministic fallback verified.
- Call `/api/tutor` with a test session; provider/fallback/audit verified.
- Record provider/model/token usage if available.

### 3.3 Restart / redeploy

- Redeploy previous known-good AI image/JAR after committing/tagging release candidates.
- Switch `AI_PROVIDER`/`AI_API_KEY` or redeploy previous AI image.
- Tutor deterministically degrades on provider loss.

---

## 4. Backend (Kotlin/Spring Boot)

### 4.1 Build

- `./gradlew clean build -x test` produces `backend/build/libs/elekeza-backend-0.0.1-SNAPSHOT.jar`.
- Verify JAR size ~97 MB; check `PORT` environment variable.
- Build configures `SPRING_PROFILES_ACTIVE=${SPRING_PROFILES_ACTIVE:-dev}`.

### 4.2 Runtime

- `java -jar elekeza-backend-0.0.1-SNAPSHOT.jar`
- Environment variable `PORT` configures HTTP port; default 8080.
- Actuator health at `http://localhost:$PORT/actuator/health`; database component healthy when migrations applied.
- `ProductionSafetyGuard` enforces production guardrails; configure `app.institution.approval-required=true` for prod.

### 4.3 Integration tests

- Run `./gradlew cleanTest test` (453 tests, 0 failures/errors/skipped on H2 in PostgreSQL mode).
- Optional: run against real PostgreSQL gate database (staging-gate.sh verified path).

### 4.3 Rollback

- Redeploy previous JAR after committing/tagging release candidate.
- Flyway forward-only for any schema fixes.

---

## 5. Frontend (Next.js)

### 5.1 Build

- `cd frontend && npm run build` (requires `NEXT_PUBLIC_API_URL` env var; no `/api` suffix; public origin).
- Production build generates 61 static pages and a PWA service worker.
- `NEXT_PUBLIC_SENTRY_DSN` may be set; no secrets in `.env*` under Docker build context.
- `npm run tsc --noEmit` exits 0.

### 5.2 Runtime

- `npm start` serves the production Next build.
- Health: `/login` 200; synthetic auth flow (register → login → `/api/auth/me` 200 STUDENT → `/api/deadlines` 200).
- PWA service worker registered at `/sw.js` with scope `/`.

### 5.3 Rollback

- Redeploy previous build tag or redeploy previous Docker image.
- Never deploy a build without `NEXT_PUBLIC_API_URL`.

---

## 6. Email integration

### 6.1 Config

- SMTP: `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`.
- Default provider: `JavaMailEmailProvider`.
- Always configure rate limits: `LOGIN_MAX_ATTEMPTS`, `LOGIN_RATE_LIMIT_WINDOW_SECONDS`.
- Forgot-password and reset submission rate limits enforced; uniform response.

### 6.2 Startup

- Verify SMTP connectivity with a no-op `ehlo`/`noop`.
- Test `forgot-password` and `reset-password` through full cycle without SMTP (mock mode): admin UI shows appropriate messages; email content stored in `EmailDelivery` entity for admin visibility.

### 6.3 Production (live SMTP)

- Only enable live SMTP when `MAIL_*` credentials are confirmed and verified.
- `forgot-password` → receives reset link; `reset-password` → refresh-token revoked; `forgot-password` response uniform regardless of SMTP status.
- Never expose real email addresses through admin dashboards (masking applied).

### 6.4 Rollback

- Switch `EMAIL_PROVIDER=mock` or remove `MAIL_*` credentials; restart backend.
- Admin can still view email sends in `EmailDelivery` entity.

---

## 7. SMS integration

### 7.1 Config

- `AFRICA_TALKING_USERNAME`, `AFRICA_TALKING_API_KEY`, `AFRICA_TALKING_SENDER_ID`, `AFRICA_TALKING_BASE_URL`, timeouts.
- `SMS_RETRY_MAX_ATTEMPTS`, `SMS_RETRY_BASE_BACKOFF_SECONDS`, `SMS_RETRY_SWEEP_MS`.
- `AFRICA_TALKING_DLR_SECRET` for DLR callback validation.

### 7.2 Mock mode (dev/test)

- `SMS_PROVIDER=mock` → `MockSmsProvider`; no external calls.
- `SMS_PROVIDER=real` with no credentials → provider code throws `SmsProviderException` immediately; dev/test live refusal.

### 7.3 Live mode (requires credentials)

- `SMS_PROVIDER=real` with all required fields.
- Provider contract: form-urlencoded, `username`, `to`, `message`, `from`, `apiKey` header, timeouts, JSON parsing, no fabricated IDs.
- Delivery ledger: `SmsDelivery` entity stores structured records (masked recipient, retry count, idempotency key, DLR state).
- Bounded retry via `@Scheduled` with `@EnableScheduling` in `ElekezaApplication`.
- Permanent failure handling: never retried; transient failures back off per config.
- DLR callback at `POST /api/sms/delivery-report`; Spring Security ignores CSRF for this endpoint.

### 7.4 Production

- Only enable live SMS when all required fields are confirmed and the provider code passes unit tests.
- Admin API `GET /api/admin/deliveries` masks recipient; DLR callback updates delivery state.

### 7.5 Rollback

- Switch `SMS_PROVIDER=mock`; restart backend.
- Admin can still view SMS sends in `SmsDelivery` entity.

---

## 8. Storage (Cloudflare R2 or Local Disk)

### 8.1 Config (local disk, dev default)

- `STORAGE_PROVIDER=local` (dev); `STORAGE_PROVIDER=cloudflare_r2` (prod default).
- `UPLOAD_DIR` configurable (default `backend/upload`).
- `MAX_UPLOAD_BYTES` (default 50MB).
- `CLOUDFLARE_R2_ACCOUNT_ID`, `CLOUDFLARE_R2_BUCKET_NAME`, `CLOUDFLARE_R2_ACCESS_KEY_ID`, `CLOUDFLARE_R2_SECRET_ACCESS_KEY`, `R2_ENDPOINT` (prod).

### 8.2 Local disk (dev)

- `LocalDiskStorageProvider` with tenant-aware keys (`institutions/{id}/content/...` or `users/{id}/content/...`).
- Path traversal protection: segments starting with `..` are blocked/replaced with safe form `..-..-pwned.txt`.
- Private objects by default.
- No signed URLs.

### 8.3 Cloudflare R2 (prod)

- `CloudflareR2Provider` with real S3 client/presigner.
- Credential management via application.yaml env vars.
- Configurable bucket and endpoint.
- Upload/download/delete with MIME validation and file-size restrictions.
- Private objects by default; signed download URLs with short TTL.
- Content-type enforcement via server-side MIME map.
- Upload failure handling, MD5 ETag generation.
- `StorageMaintenanceService` orphan scan/cleanup scheduled daily (dry-run default).

### 8.4 Production

- Only enable R2 when all required credentials are confirmed.
- Admin: `GET /api/admin/storage/orphans` (dry-run param).

### 8.5 Rollback

- Switch `STORAGE_PROVIDER=local` or remove R2 credentials; restart backend.
- Admin can still view storage orphans.

---

## 9. Payment reconciliation (M-Pesa/Daraja)

### 9.1 Config

- `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, `MPESA_PASSKEY`, `MPESA_SHORTCODE`, `MPESA_CALLBACK_URL`.
- `MPESA_ENVIRONMENT=live` (prod default) or `sandbox`.
- `FEES_MPESA_MODE=live` (prod); demo seed off in prod.

### 9.2 Callback authentication

- Validated against M-Pesa-provided `Authorization` header; timestamps validated to prevent replay.
- Callback endpoint expects signed payload; reconciliation service resolves matching school/learner/reference.

### 9.3 Transaction validation

- STK initiation creates a pending record; callback validates and finalises; unknown callbacks retained in audit log.
- Idempotency key ensures one callback per unique transaction.

### 9.4 Reconciliation service

- `MpesaService` persists unknown/mismatch events; `MpesaEntities.findByStatusInOrderByCreatedAtDesc`.
- Platform admin reconciliation queue (`/api/admin/reconciliation`, `failedPayments`, `resolveReconciliation`).
- 43 M-Pesa tests across 8 classes pass (internal).

### 9.5 Production

- Only enable live M-Pesa when sandbox credentials approved and one valid payment creates exactly one correct record/receipt despite duplicate/replayed callbacks.

### 9.6 Rollback

- Switch `FEES_MPESA_MODE=mock`; restart backend; guard refuses prod boot with mock.

---

## 10. Backup and recovery

### 10.1 Backup script

```bash
#!/usr/bin/env bash
# scripts/backup-database.sh
# pg_dump -Fc → compressed custom format
# sha256 checksum → checksum file
# Optional: OpenSSL AES-256 encryption via BACKUP_ENCRYPTION_KEY_FILE
# Offsite dir copy → BACKUP_OFFSITE_DIR
# rclone remote upload → BACKUP_OFFSITE_REMOTE
# Retention: default 30 days; never overwrites newest; removes files older than N days
```

- Must run on host with `pg_dump`, `sha256sum`, optional `openssl`.
- Never overwrites newest backup; removes files older than `BACKUP_RETENTION_DAYS`.
- Checksum file named `backup-YYYYMMDD-HHMMSS.sha256`.

### 10.2 Restore script

```bash
#!/usr/bin/env bash
# scripts/restore-database.sh
# Verify checksum; refuse if DB already exists (prevent overwrite)
# Decrypt .dump.enc if encrypted
# Restore new DB (different name; do not overwrite existing)
# Verify tables/Flyway on restored DB
# Output verification summary
```

- Precondition: backup file present; checksum verified.
- Refuses if target database already exists (overwrite guard).
- After restore: verify expected tables and Flyway version.

### 10.3 Self-test drill

- Execute backup script → capture dump, checksum, encrypted copy.
- Execute restore script into an isolated temporary database.
- Verify: 62 tables, 592 constraints, 93 foreign keys, Flyway version matches, backend health 200 on restored DB, overwrite guard verified.
- **Result: PASS** (recorded in release evidence).

### 10.4 Scheduled backup

- **Not deployed** in this environment; cron or Task Scheduler example in `scripts/backup-cron.example`.
- Recommended: run daily during low-usage window; retain 30 days; keep 3 offsite copies.

### 10.5 Disaster recovery

- Restore-from-backup into new database is an incident-commander decision.
- Validate with Hibernate `validate` before repointing application.
- Preserve evidence (checksums, encrypted originals) in offsite storage.

---

## 11. Platform administration health

### 11.1 Health tab (frontend)

- Backend `/actuator/health` → component/circuit-breaker state.
- Integration health scan (no secret values).
- Backup status query `GET /api/system/backups` → scanned/referenced/deleted/orphan counts.
- Storage orphan scan `GET /api/storage/orphans` → dry-run option.

### 11.2 Audit tab

- Comprehensive audit log entries covering: auth, admin, content, payment, quiz, learner, device, tutor, curriculum, privacy, **plus Phase II**: AI usage records, SMS delivery records, email delivery records, payment reconciliation events, institution approval audit.

### 11.3 Feature flags

- Platform admin can enable/disable features via admin UI; flags stored in application config.

### 11.4 Backups and orphans

- `GET /api/system/backups` → backup status (scanned, referenced, deleted counts).
- `GET /api/storage/orphans?dryRun=true` → scan without deleting.

---

## 12. Release procedure

Full procedure in the release checklist (`ELEKEZA_RELEASE_CHECKLIST.md`). Key steps:

1. Verify reviewed commit/tag; clean deployment from approved branch.
2. Target PostgreSQL version passes `scripts/staging-gate.sh` (all V1–V23 migrations, prod boot, no demo admin, synthetic auth flow).
3. Docker images build, compose/staging starts, health checks pass, TLS/HSTS/secure cookies verified on real domain (if applicable).
4. Backend, frontend, AI offline suites and browser suite pass on that commit; live AI smoke + fallback test pass on staging.
5. Cross-tenant/authorisation tests pass; manual security verification of admin boundaries.
6. Offsite encrypted backup + schedule + PITR decision active; restore drill into isolated DB completed within RTO.
7. Password reset works through real SMTP; SMS messaging verified in sandbox (or formally disabled); Daraja sandbox acceptance proves one valid payment creates exactly one correct record/receipt despite duplicate/replayed callbacks.
8. Storage decision implemented: R2 wired/tested or approved durable local disk with backup/restore and single-instance constraint.
9. Platform-admin operational controls required for pilot delivered or formally deferred.
10. Data export and legal/data-protection review completed.
11. Full 20-step onboarding scenario completed with synthetic data and then with a pilot school without manual DB editing.
12. Accessibility: keyboard-only and screen-reader checks on core learner/teacher/guardian flows completed.

**Do not commit, push, tag or deploy** until all above are satisfied and release candidate checklist is complete.

---

## Appendices

### A. Environment variable reference

See `ELEKEZA_MASTER_PRODUCTION_READINESS.md` §23 for complete reference.

### B. Docker compose review

`docker-compose.yml` defines: postgres 16-alpine, redis:7-alpine (unused), backend, AI, frontend, nginx, health checks, log rotation, render.yaml overlay.

### C. Emergency contacts and escalation

Documented in the runbook historical sections; production incident command decides restore-from-backup vs forward fix.

### D. Glossary

- `ProductionSafetyGuard` — Kotlin guard that rejects mock AI/SMS/email/storage and non-live M-Pesa on `prod`.
- `staging gate` — `scripts/staging-gate.sh` validates migrations, prod boot, frontend health, synthetic auth.
- `ProductionSafetyGuard` — enforces production runtime guardrails.
- `Phase II` — SMS provider rewrite, R2 storage, AI usage observability, platform admin controls, school approval, payment reconciliation, encrypted backup/restore, V23 migration.
- `Phase III` — final release candidate audit and engineering closure.
