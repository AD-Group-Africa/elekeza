# 09 — PRODUCTION READINESS

> **No deployment, push or public exposure was performed.** Nothing here is authorised implicitly by
> this audit.

## 1. Verdict

| Target | Verdict | Basis |
|---|---|---|
| **Controlled pilot (single school, supervised)** | **CONDITIONAL GO** | Core runs; 432 backend / 101 frontend / 603 AI tests green; prod profile boots on real PostgreSQL; auth, RBAC, CSRF, CORS and guardian revocation verified. Conditions in §2. |
| **Staging release** | **NO-GO** | PostgreSQL 16 gate open (B-01); no deployment has ever been executed from this tree; **password reset is inert** without SMTP (B-07). |
| **Public production** | **NO-GO** | All of the above, plus: no live payment path, no SMS/email delivery, no observability, no per-learner deletion, unresolved dependency advisories, no compliance review for children's data. |

## 2. Conditions attached to the conditional pilot GO

1. PostgreSQL **16** migration gate executed (B-01).
2. SMTP configured **or** password reset explicitly descoped for the pilot cohort (B-07).
3. AI provider key supplied, or the pilot formally accepted as running deterministic-only (B-03).
4. Demo seed confirmed OFF on the host and `SECURE_COOKIES=true` with real TLS.
5. Off-site backups enabled and one restore drill performed.
6. Owner authorisation for the AI fail-closed change (B-04).

## 3. Build and deployment verification

| Check | State |
|---|---|
| Backend production artifact (`bootJar`) | ✅ builds (101 MB fat JAR) |
| Frontend production build (`next build --webpack`) | ✅ exit 0, 69 routes |
| AI service container | ◐ `Dockerfile` present; **not built here** (Docker daemon down) |
| Prod profile boots | ✅ **after the D-01 fix** — 21/21 migrations, `validate`, health UP |
| Environment separation | ✅ dev / test / docker / prod profiles; prod fail-fasts on missing secrets |
| Database connectivity | ✅ verified against real PostgreSQL |
| Migration execution | ✅ on PG 15; ❌ unverified on PG 16 |
| CORS | ✅ allowlist enforced (evil origin 403) |
| Authentication configuration | ✅ cookies, CSRF, refresh rotation, logout verified |
| HTTPS | ❌ not verified — no host/TLS provisioned |
| Secrets management | ✅ `render.yaml` uses `sync: false`; no secrets in the repo |
| Health checks | ✅ `/actuator/health` → UP; `show-details: never` |
| Logging | ◐ requestId correlation in the log pattern; no structured security events |
| Monitoring | ❌ none configured (no Sentry DSN; Langfuse self-disables) |
| Backups | ◐ `scripts/db-backup.sh` + `db-restore-drill.sh` exist; drill **not re-executed here** |
| Restore procedure | ◐ documented; unverified in this pass |
| Deployment rollback | ◐ Render keeps prior deploys; Netlify rollbacks available; **not rehearsed** |
| Domain configuration | ❌ none |
| Mobile API configuration | ◐ Capacitor config points at the app origin; not exercised |

## 4. Reassessed hosting cost

The previously quoted **USD 58–88/month** was based on older plan names. Reassessed against
provider pricing checked on 2026-12-04.

**Provider list prices (verified today):**

| Provider / plan | Price |
|---|---|
| Render web service — `0.5c-512mb` (legacy "starter") | **$7/mo** (0.5 CPU, 512 MB) |
| Render web service — `1c-2g` (legacy "standard") | **$25/mo** (1 CPU, 2 GB) |
| Render web service — `2c-4g` (legacy "pro") | **$85/mo** |
| Render Postgres — `0.1c-256mb` | **$6/mo** |
| Render Postgres — `0.5c-1g` | **$19/mo** |
| Render Postgres — `1c-2g` | **$40/mo** |
| Render Postgres — `1c-4g` | **$55/mo** |
| Render workspace — Hobby / Pro | **$0 / $25 per month** |
| Netlify — Free / Personal / Pro | **$0 (300 credits) / $9 / $20** (Pro now unlimited members) |

**What `render.yaml` actually requests:** `plan: standard` for **both** backend and AI = 1 CPU / 2 GB
each. The file also explains why Starter is unsafe: Spring Boot + Hibernate will OOM-loop in 512 MB,
and the AI service needs room for Tesseract/OCR and pandas.

**Reassessed monthly cost:**

| Line item | Pilot (recommended) | Minimum (degraded) |
|---|---|---|
| Backend `1c-2g` | $25 | $7 (0.5c-512mb — documented OOM risk) |
| AI service `1c-2g` | $25 | $7 (OCR/pandas risk) |
| Render Postgres `0.5c-1g` | $19 | $6 (0.1c-256mb) |
| Netlify (frontend) | $20 (Pro) | $0 (Free, 300 credits — pauses when exhausted) |
| Render workspace | $0 (Hobby) | $0 |
| **Subtotal** | **$89/mo** | **$20/mo** |
| Postgres `1c-2g` instead of 0.5 GB | **$110/mo** | — |
| Add Render workspace Pro | **$114–135/mo** | — |

**Conclusion: the old $58–88 figure is too low.** Realistic pilot cost is **≈ $89/month**, rising to
**≈ $110–135/month** if the database gets 2 GB and the team needs the Pro workspace. The $20/month
configuration is technically deployable but is the configuration `render.yaml` itself warns against.

Additional recurring costs not in any estimate above: AI provider usage (Groq/OpenAI per-token, only
once a real key exists), Daraja transaction fees, Africa's Talking per-SMS, and R2 storage/egress.

## 5. Operational risks

| Risk | Severity | Note |
|---|---|---|
| Starter tier sleeps → first tutor request appears broken | High | `render.yaml` requires a keep-alive cron; without it the pilot's first impression is a timeout |
| Single backend instance, in-process rate limiting | Medium | Fine for one cohort; not for scale |
| No error tracking | Medium | A pilot bug degrades silently |
| Local-disk uploads without R2 | Medium | Content lost on redeploy |
| No restore drill in this pass | High | Backups that have never been restored are a hypothesis |
| PG16 unverified | High | The only specified version never exercised |

## 6. Demo / exhibition readiness

**Demonstrable today, without credentials:**

- Landing/marketing route tree, login, registration.
- Learner, teacher, guardian and school-admin surfaces across 69 built routes.
- Role separation and tenancy refusals (403s) live.
- Guardian revocation behaviour, including "revoked guardian loses access immediately".
- AI fail-closed behaviour and honest degradation ("Something went wrong on our side") — a *good*
  thing to show, not a weakness.

**Not demonstrable without credentials (do not promise these live):**

- A real AI-generated lesson, quiz or tutor reply.
- Any live M-Pesa payment.
- SMS or email actually arriving.
- The Android app installed on a phone.

**Do not present the absent CSV dataset or the "5,787 learners" figures as validated data.**
