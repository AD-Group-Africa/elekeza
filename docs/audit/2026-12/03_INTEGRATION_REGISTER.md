# 03 — INTEGRATION REGISTER

Verification levels, each recorded separately as the mission requires:
**exists** → **compiles** → **runs** → **connects** → **complete workflow** → **automated tests** →
**credentials/approval needed**.

Legend: ✅ verified in this audit (2026-12-04) · ◐ inherited evidence, not re-executed ·
❌ not done · ⊘ blocked externally.

---

## 1. Register

### I-01 — Next.js frontend ↔ Spring Boot backend

| Field | Value |
|---|---|
| Exists | ✅ `next.config.ts` rewrite `/api/*` → `NEXT_PUBLIC_API_URL`; one axios client in `src/lib/api/` |
| Compiles | ✅ `tsc --noEmit` exit 0; `next build --webpack` exit 0 (69 routes) |
| Runs | ✅ Frontend build produced; backend prod profile booted |
| Connects | ◐ Proxied calls not exercised in a browser here; the backend was exercised directly over HTTP |
| Complete workflow | ◐ Auth workflow verified **against the API**, not through the UI |
| Automated tests | ✅ 101 Vitest tests; 9 Playwright specs exist but **were not run** |
| Needs | Nothing external |
| Classification | **Implemented and partially verified** |

### I-02 — Spring Boot ↔ PostgreSQL

| Field | Value |
|---|---|
| Exists | ✅ HikariCP + PostgreSQL driver + Flyway |
| Compiles | ✅ |
| Runs | ✅ Booted against real PostgreSQL 15.17 |
| Connects | ✅ 21/21 migrations; 62 tables; Hibernate `ddl-auto: validate` passed |
| Complete workflow | ✅ Register → login → authenticated read → refresh → logout, all persisted |
| Automated tests | ◐ Backend suite uses H2 (MODE=PostgreSQL), not PostgreSQL. The **PG path is verified only by this manual gate** |
| Needs | PostgreSQL **16** for the specified target |
| Classification | **Complete and verified (on PG 15) — PG 16 gate open** |

### I-03 — Backend ↔ FastAPI AI service

| Field | Value |
|---|---|
| Exists | ✅ `AiClient`, `RealAiClient`, `X-Internal-Key`, `ai.internal-secret` |
| Compiles | ✅ |
| Runs | ✅ AI service booted (`/health` 200); backend reports `providerConfigured: true` |
| Connects | ✅ Handshake proven at the AI boundary: no key → **401**, valid key → 200, incl. `/docs` |
| Complete workflow | ◐ **Not** proven end-to-end from a backend request to a provider response. Tutor correctly returns 400 without lesson context; a positive AI round-trip needs a seeded lesson **and** a real provider key |
| Automated tests | ✅ 603 AI tests pass; ◐ no cross-service integration test executes backend→AI |
| Needs | Real `AI_API_KEY`; also `AI_INTERNAL_SECRET` must equal `INTERNAL_SECRET` |
| Classification | **Implemented, partially verified — blocked on provider key** |

### I-04 — Frontend ↔ AI capabilities

| Field | Value |
|---|---|
| Exists | ✅ Tutor UI (`features/tutor`), adaptation UI, read-aloud |
| Compiles / Runs | ✅ Build green |
| Connects | ❌ Not exercised in a browser |
| Complete workflow | ❌ |
| Automated tests | ◐ component-level only |
| Classification | **Implemented but unverified** |

### I-05 — Android ↔ Backend

| Field | Value |
|---|---|
| Exists | ✅ Capacitor 8 shell (`frontend/android`) — **not** a native Kotlin app |
| Compiles | ❌ Not built here (no Gradle invocation for the Android project) |
| Runs / Connects | ❌ |
| Complete workflow | ❌ |
| Automated tests | ❌ |
| Classification | **Partially implemented** (web wrapper; no native verification) |

### I-06 — M-Pesa / Daraja ↔ Backend

| Field | Value |
|---|---|
| Exists | ✅ `MpesaGateway`, `MpesaController` (`/api/payments/callback`), `MpesaPaymentListener`, V18 integrity migration |
| Compiles | ✅ (inside the green backend build) |
| Runs | ◐ Mock mode only |
| Connects | ❌ No Daraja credentials |
| Complete workflow | ❌ |
| Automated tests | ◐ payment-integrity tests exist in the 432-test suite |
| Needs | `MPESA_CONSUMER_KEY/SECRET/PASSKEY/SHORTCODE/CALLBACK_URL` + `MPESA_MODE=live`; edge signature verification is a deployment obligation |
| Classification | **Blocked by external dependency** |

### I-07 — SMS (Africa's Talking) ↔ Backend

| Field | Value |
|---|---|
| Exists | ✅ `SmsProvider`, `AfricaTalkingSmsProvider`, `MockSmsProvider`, `SmsResult` |
| Compiles | ✅ |
| Runs | ◐ Mock |
| Connects | ❌ |
| Automated tests | ◐ provider-level only |
| Needs | `AFRICA_TALKING_API_KEY`, `AFRICA_TALKING_SENDER_ID` |
| Classification | **Blocked by external dependency** |

### I-08 — Email ↔ Backend

| Field | Value |
|---|---|
| Exists | ✅ `EmailProvider`, `JavaMailEmailProvider`, `MockEmailProvider` |
| Compiles | ✅ |
| Runs | ◐ Mock. **Password-reset tokens are created but no mail is sent.** |
| Connects | ❌ |
| Needs | `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD` |
| Classification | **Blocked by external dependency** |

### I-09 — USSD ↔ Backend

| Field | Value |
|---|---|
| Exists | ❌ **Zero references** to USSD in backend or frontend (verified by search) |
| Classification | **Missing** |

### I-10 — Storage (Cloudflare R2)

| Field | Value |
|---|---|
| Exists | ✅ `STORAGE_PROVIDER` switch; R2 config keys; local-disk default |
| Connects | ◐ Local disk only |
| Needs | `CLOUDFLARE_R2_*` |
| Classification | **Blocked by external dependency** (local disk sufficient for pilot) |

### I-11 — Analytics ↔ Database

| Field | Value |
|---|---|
| Exists | ✅ `analytics` package, role-scoped dashboards |
| Connects | ✅ Authorization verified for guardians via the revocation suite (revoked guardian's analytics feed closes) |
| Complete workflow | ◐ **Not re-checked for fabricated vs real values in this audit** |
| Classification | **Implemented, partially verified** |

### I-12 — Deployment ↔ Services

| Field | Value |
|---|---|
| Exists | ✅ `render.yaml` (backend + AI), `frontend/netlify.toml`, `docker-compose.yml`, `docker-compose.tls.yml`, nginx templates |
| Compiles | ✅ both app artifacts built |
| Runs | ◐ Local prod-profile boot verified; **no deployment performed** (not authorised) |
| Needs | Host, domain, DNS, TLS, secrets, keep-alive cron on starter tier |
| Classification | **Implemented, not deployed** |

### I-13 — Redis

| Field | Value |
|---|---|
| Exists | ✅ in `docker-compose.yml` only |
| Connects | ❌ **Not consumed by any backend code** |
| Classification | **Missing (unused)** — acceptable for single-instance pilot |

### I-14 — Observability (Sentry / Langfuse)

| Field | Value |
|---|---|
| Exists | ◐ Langfuse client self-disables without keys; Sentry config files are **empty (0 bytes)** |
| Connects | ❌ |
| Needs | DSNs / keys |
| Classification | **Missing** |

---

## 2. Summary

| Classification | Count | Integrations |
|---|---|---|
| Complete and verified | 0 | — (I-02 comes closest: verified on PG 15, not the specified 16) |
| Implemented, partially verified | 4 | I-01, I-02, I-03, I-11 |
| Implemented but unverified | 1 | I-04 |
| Partially implemented | 1 | I-05 |
| Blocked by external dependency | 4 | I-06, I-07, I-08, I-10 |
| Implemented, not deployed | 1 | I-12 |
| Missing | 3 | I-09 (USSD), I-13 (Redis unused), I-14 (observability) |

**Zero integrations are "complete and verified" end-to-end**, because the product's
credential-gated paths (payments, SMS, email, storage, real AI) have no credentials in this
environment, and no deployment was authorised. This is the honest position — not a claim that
nothing works. The *credential-free* core (auth, RBAC, tenancy, migrations, frontend build,
guardian authorization) **is** verified.

## 3. Credentials and approvals required

| Integration | Variables | Also required |
|---|---|---|
| AI provider | `AI_API_KEY` (Groq/OpenAI/Anthropic/Google) | AI r3 release authorisation |
| M-Pesa | `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, `MPESA_PASSKEY`, `MPESA_SHORTCODE`, `MPESA_CALLBACK_URL` | Daraja app approval; public HTTPS callback; edge signature verification |
| SMS | `AFRICA_TALKING_API_KEY`, `AFRICA_TALKING_SENDER_ID` | Sender ID approval |
| Email | `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD` | SMTP provider |
| Storage | `CLOUDFLARE_R2_ACCOUNT_ID`, `..._BUCKET_NAME`, `..._ACCESS_KEY_ID`, `..._SECRET_ACCESS_KEY` | R2 bucket |
| Observability | `SENTRY_DSN_*`, `LANGFUSE_*` | Accounts (pilot-optional) |
| Deploy | DB/JWT/CORS/URL secrets | Owner authorisation to deploy + host/domain/TLS |
