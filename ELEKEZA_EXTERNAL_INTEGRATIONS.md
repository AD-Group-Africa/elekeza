# Elekeza External Integrations

**Date:** 2026-12-19 (Phase III update)
**Repository:** `consolidation/2026-11-19` @ `6247791e8feda831bea3ca77f6cbdfc50d2bb37d`
**Final classification:** DEVELOPMENT NEARLY COMPLETE — SPECIFIC RELEASE BLOCKERS REMAIN

> This document is the authoritative external integrations reference. It supersedes all prior versions. Historical audit reports remain in the repository as history.

---

## 1. AI provider (Groq/OpenAI/Anthropic/Google)

### 1.1 Configuration

- `AI_PROVIDER` — `groq` (local dev), `openai`, `anthropic`, `google`.
- `AI_API_KEY` — provider API key.
- `AI_SERVICE_URL` — FastAPI AI service base URL (default `http://localhost:8000`).
- `AI_INTERNAL_SECRET` — shared secret between backend and AI service.
- `AI_CLIENT_TYPE` — `mock` (dev) or `real` (prod).
- `AI_PROVIDER` — `groq` (local dev), `openai`, `anthropic`, `google`.
- `AI_API_KEY` — provider API key.
- Model: `qwen/qwen3.8-27b` (Groq, local dev) across all stages.
- `AI_PRICING_JSON` — JSON pricing table for cost estimation.
- `AI_QUOTA_ENABLED` — `true`/`false`.
- `AI_TIMEOUT_SECONDS` — 30 (dev) / 120 (prod).

### 1.2 Verification status

- **Offline:** 605 tests passed, 58 deselected, 4 warnings.
- **Live smoke:** 3 passed (health, simplify, quiz) — 20.72s.
- **Backend→AI roundtrip:** adapted lesson+quiz, tutor provider/fallback/audit verified.
- **Usage accounting:** per-request tokens/cost recorded when available; null when provider usage or pricing unavailable.
- **Quota enforcement:** configurable per school or global; admin APIs for quota management.

### 1.3 Missing items

- Production API key with quota/rate-limit approval.
- Langfuse keys/host for optional tracing (not configured).
- Provider rate-limit handling under burst load (currently graceful fallback).

### 1.4 Test procedure

1. Set `AI_PROVIDER=groq`, `AI_API_KEY=<key>`, `AI_CLIENT_TYPE=real`.
2. Start AI service; verify `/health` returns 200.
3. Call `/api/simplify` and `/api/quiz` with test payload; verify provider reply and deterministic fallback.
4. Call `/api/tutor` with test session; verify provider/fallback/audit.
5. Verify AI usage records appear in `ai_usage_records` table.
6. Verify admin API `/api/admin/ai-usage` returns usage data.
7. Verify quota enforcement blocks when limit exceeded.

---

## 2. M-Pesa / Daraja

### 2.1 Configuration

- `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, `MPESA_PASSKEY`, `MPESA_SHORTCODE`, `MPESA_CALLBACK_URL`.
- `MPESA_ENVIRONMENT` — `sandbox` or `live`.
- `FEES_MPESA_MODE` — `mock` (dev) or `live` (prod).

### 2.2 Verification status

- **Internal tests:** 43 M-Pesa tests across 8 classes, all passing.
- **Live/sandbox:** **NOT VERIFIED** — no credentials available.
- **Phase II addition:** `PaymentReconciliationEvent` entity; `MpesaService` persists unknown/mismatch events; platform admin reconciliation queue.

### 2.3 Missing items

- Sandbox app key/secret/passkey/shortcode.
- HTTPS callback URL (production or tunnel).
- Production approval for live transactions.

### 2.4 Test procedure (when credentials available)

1. Configure sandbox credentials and callback URL.
2. Initiate STK push for a test amount.
3. Verify callback received and processed.
4. Verify exactly one record/receipt created.
5. Test duplicate/replayed callback → idempotency enforced.
6. Test unknown transaction → reconciliation queue.
7. Verify reconciliation UI shows event.

---

## 3. Africa's Talking SMS

### 3.1 Configuration

- `AFRICA_TALKING_USERNAME`, `AFRICA_TALKING_API_KEY`, `AFRICA_TALKING_SENDER_ID`, `AFRICA_TALKING_BASE_URL`.
- `AFRICA_TALKING_TIMEOUT_MS`, `AFRICA_TALKING_CONNECT_TIMEOUT_MS`.
- `AFRICA_TALKING_DLR_SECRET`.
- `SMS_RETRY_MAX_ATTEMPTS`, `SMS_RETRY_BASE_BACKOFF_SECONDS`, `SMS_RETRY_SWEEP_MS`.

### 3.2 Verification status

- **Provider rewrite:** form-urlencoded contract, username config, proper API contract (`to`, `message`, `from`, `apiKey` header), timeouts, JSON parsing, no fabricated IDs, dev/test live refusal, masked logs.
- **Delivery ledger:** `SmsDelivery` entity with structured records, idempotency keys, bounded retry, permanent/transient exception distinction, DLR callback.
- **Tests:** `AfricaTalkingSmsProviderTest`, `SmsDeliveryServiceTest` (17 tests), `NotificationServiceTest` — all pass.
- **Live/sandbox:** **NOT VERIFIED** — no credentials.

### 3.3 Missing items

- API key, username, sender ID approval.
- Sandbox test number and callback URL for DLR.

### 3.4 Test procedure (when credentials available)

1. Set `SMS_PROVIDER=real` with all required fields.
2. Send a test SMS to a sandbox number.
3. Verify delivery ledger record created (masked recipient).
4. Verify DLR callback received and processed.
5. Test retry on transient failure.
6. Test permanent failure (invalid number) → not retried.
7. Verify idempotency duplicate → ignored.

---

## 4. SMTP (Email)

### 4.1 Configuration

- `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`.
- `EMAIL_PROVIDER` — `mock` (dev) or `real` (prod).

### 4.2 Verification status

- **Internal:** forgot-password and reset lifecycle tests pass; refresh-token revocation verified; uniform response.
- **Phase II addition:** `EmailDelivery` entity for admin visibility.
- **Live:** **NOT VERIFIED** — no credentials.

### 4.3 Missing items

- SMTP host/port/username/password.
- Verified sender domain.

### 4.4 Test procedure (when credentials available)

1. Configure SMTP credentials.
2. Trigger `forgot-password` for a test account.
3. Verify email received with reset link.
4. Click reset link; verify password changed.
5. Verify refresh tokens revoked.
6. Verify email delivery recorded in `EmailDelivery` entity.
7. Verify admin can view delivery status (masked recipient).

---

## 5. Cloudflare R2 (Object Storage)

### 5.1 Configuration

- `STORAGE_PROVIDER` — `local` (dev) or `cloudflare_r2` (prod).
- `CLOUDFLARE_R2_ACCOUNT_ID`, `CLOUDFLARE_R2_BUCKET_NAME`, `CLOUDFLARE_R2_ACCESS_KEY_ID`, `CLOUDFLARE_R2_SECRET_ACCESS_KEY`, `R2_ENDPOINT`.

### 5.2 Verification status

- **Implementation:** `CloudflareR2Provider` with S3 client/presigner, credential management, configurable bucket/endpoint, upload/download/delete, MIME validation, file-size restrictions, tenant-aware keys, private objects by default, signed URLs, fail-closed.
- **Tests:** `CloudflareR2ProviderTest`, `LocalDiskStorageProviderTest`, `ContentStorageApiTest`, `ContentUploadSecurityTest` — all pass.
- **Live:** **NOT VERIFIED** — no credentials.

### 5.3 Missing items

- Cloudflare account, bucket, access key, secret key, endpoint.

### 5.4 Test procedure (when credentials available)

1. Configure R2 credentials.
2. Upload a test file; verify stored in R2.
3. Download; verify content matches.
4. Delete; verify removed.
5. Verify private access (no public URL).
6. Verify signed URL expires.
7. Verify tenant isolation (cross-tenant access denied).
8. Run orphan scan.

---

## 6. Observability (Langfuse, Sentry)

### 6.1 Langfuse (AI tracing)

- `LANGFUSE_PUBLIC_KEY`, `LANGFUSE_SECRET_KEY`, `LANGFUSE_HOST`.
- **Status:** Optional; not configured. AI usage accounting is implemented via custom entities (`ai_usage_records`, `ai_usage_quotas`) and platform-admin APIs; Langfuse is an optional enhancement.

### 6.2 Sentry (Error tracking)

- `SENTRY_DSN` (backend), `NEXT_PUBLIC_SENTRY_DSN` (frontend).
- **Status:** Env vars exist; SDK wiring not confirmed.

---

## 7. Hosting and deployment

### 7.1 Render (backend + AI)

- `render.yaml` defines backend (prod profile) and AI web services.
- Backend: `SPRING_PROFILES_ACTIVE=prod`, `PORT`, DB env vars.
- AI: `AI_PROVIDER`, `AI_API_KEY`, `INTERNAL_SECRET`.

### 7.2 Netlify (frontend)

- `NEXT_PUBLIC_API_URL` (required at build; no `/api` suffix; public origin).
- `NEXT_PUBLIC_SENTRY_DSN` (optional).

### 7.3 Docker Compose

- `docker-compose.yml`: postgres 16-alpine, redis 7-alpine (unused), backend (docker profile), AI, frontend, nginx.
- Health checks, log rotation, volume mounts.
- **Runtime verification:** **NOT PERFORMED** (Docker daemon down).

---

## 8. Redis (unused)

- `REDIS_HOST`, `REDIS_PASSWORD` provisioned in compose.
- Application code does not use Redis; rate limiting is in-process.
- **Decision:** Remove from compose or implement Redis-backed rate limiting before pilot.

---

## 9. Android (if required)

- Signing key, Play account, build/pipeline.
- **Status:** Not in scope for this release.

---

## 10. Summary table

| Integration | Status | Live verified? |
|---|---|---|
| AI provider (Groq) | Implemented + tested | Yes (smoke + roundtrip) |
| M-Pesa/Daraja | Implemented + tested (internal) | No (no credentials) |
| Africa's Talking SMS | Implemented + tested (internal) | No (no credentials) |
| SMTP (Email) | Implemented + tested (internal) | No (no credentials) |
| Cloudflare R2 | Implemented + tested (internal) | No (no credentials) |
| Langfuse | Optional; not configured | N/A |
| Sentry | Env vars exist; SDK not confirmed | N/A |
| Hosting (Render/Netlify) | Config reviewed; not deployed | No |
| Docker Compose | Config reviewed; not run | No |
| Redis | Provisioned; unused by app | N/A |

---

*Phase III final update — 2026-12-19. All 4 authoritative release documents reconciled.*
