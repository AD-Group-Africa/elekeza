# PRODUCTION DEPLOYMENT ASSESSMENT

**Date:** 2026-12-13
**Probe results are from 2026-12-12 unless stated.**

## 1. Headline

There is **no reachable Elekeza deployment** today.

| Target | Probe | Result |
|---|---|---|
| `https://staging.elekeza.app` | curl | **000** — no connection |
| `https://elekeza.app/api/health` | curl | **404** |
| GitHub repository page | curl | 200 |
| Render service | not probed | unknown |
| Netlify site | not probed | unknown |

Configuration exists and is coherent. Execution does not.

## 2. Service-by-service

### Backend (Spring Boot)

| Item | State |
|---|---|
| Manifest | `render.yaml` — Docker or JVM service, `SPRING_PROFILES_ACTIVE: prod` |
| Port | App binds 8080; `render.yaml` pins `PORT: 8080`. `PORT` is otherwise ignored (defect D-2027-06) |
| Health | `/api/health` and `/actuator/health` implemented |
| Database | PostgreSQL via `SPRING_DATASOURCE_*`; Flyway runs on boot |
| Migrations | V1–V21 present; proven on PostgreSQL 15.17 only |
| Prod config | Fails fast on missing `JWT_SECRET` and `AI_INTERNAL_SECRET`; HSTS enabled |
| Keep-alive | Render cron defined (starter tier sleeps) |
| Logging | Logstash encoder present; no central sink |
| Build | `./gradlew bootJar`; 433 tests green today |

**Blockers:** no host, no database URL, no secrets, no deploy authorisation.

### Frontend (Next.js)

| Item | State |
|---|---|
| Manifest | Netlify via `@netlify/plugin-nextjs` |
| Build | `next build --webpack`; green today |
| API base | `NEXT_PUBLIC_API_URL` — must point at the backend |
| Rewrites | `next.config.ts` proxies `/api` to the backend |
| PWA | `next-pwa` runtime caching; installable |
| Capacitor | Android shell present; not built |

**Blockers:** no site, no domain, no API URL for a live backend.

### AI service (FastAPI)

| Item | State |
|---|---|
| Manifest | `ai-elewa/Dockerfile`, compose |
| Port | 8000 |
| Auth | `INTERNAL_SECRET` fail-closed |
| Provider | `AI_PROVIDER` + `AI_API_KEY` required |
| Health | `/health` (exempt from auth) |

**Blockers:** no provider key, no host, no shared secret.

### PostgreSQL

| Item | State |
|---|---|
| Version | 16 is the target; **never exercised** |
| Migrations | 21; proven on 15.17 |
| Backups | Drill recorded as passed in an earlier release lineage; **not repeated** |
| Encryption at rest | Depends on the host; not verified |
| Connection pooling | Not verified |

### Redis

Provisioned in compose, **0 references in backend code**. Remove it or use it.

## 3. Environment variables required for a real deployment

| Service | Variables (names only) |
|---|---|
| Backend | `SPRING_PROFILES_ACTIVE`, `SPRING_DATASOURCE_URL/USERNAME/PASSWORD`, `JWT_SECRET`, `AI_INTERNAL_SECRET`, `AI_SERVICE_URL`, `SECURE_COOKIES`, `APP_CORS_ALLOWED_ORIGINS`, `MAIL_HOST/USERNAME/PASSWORD/FROM`, `AFRICA_TALKING_API_KEY/SENDER_ID`, `MPESA_CONSUMER_KEY/SECRET/PASSKEY/SHORTCODE/CALLBACK_URL`, `MPESA_MODE`, `CLOUDFLARE_R2_*`, `SENTRY_DSN`, `DEMO_SEED_ENABLED` |
| Frontend | `NEXT_PUBLIC_API_URL` |
| AI | `AI_PROVIDER`, `AI_API_KEY`, `INTERNAL_SECRET`, `LANGFUSE_*` |

The names are documented in `.env.example` and `docs/operations/ELEKEZA_STAGING_ENV_TEMPLATE.env`.
No values are recorded in the repository.

## 4. CORS, TLS, cookies

| Control | State |
|---|---|
| CORS allowlist | Explicit in `SecurityConfig`; allowlisted origin gets ACAO, others 403 (prior live check) |
| TLS | Terminated by host or nginx in `docker-compose.tls.yml`; HTTP→HTTPS 301 in the TLS dry run |
| Secure cookies | `SECURE_COOKIES=true` in prod |
| HSTS | Enabled in prod |
| Domain | `elekeza.app` resolves, API path 404 |

## 5. Monitoring and operations

| Capability | State |
|---|---|
| Error tracking | Absent without `SENTRY_DSN` |
| Uptime monitoring | External only |
| Backup schedule | Not defined in the repository for the hosted database |
| Restore drill | Historical pass; not repeated |
| Runbook | `release-evidence/runbook.md` |
| Incident process | Policy template only |

## 6. What a controlled pilot deployment needs

| # | Item | Owner | Effort |
|---|---|---|---|
| 1 | Domain and DNS for `pilot.elekeza.app` | founder | 1 h |
| 2 | Render backend + managed PostgreSQL 16 | founder | 2 h |
| 3 | Netlify frontend with `NEXT_PUBLIC_API_URL` | founder | 1 h |
| 4 | Generate `JWT_SECRET`, `AI_INTERNAL_SECRET`, `SECURE_COOKIES=true` | founder | 30 min |
| 5 | SMTP account and verified sender | founder | 2 h |
| 6 | AI provider key with a monthly cap | founder | 1 h |
| 7 | Run the PG16 migration gate | engineering | 1 h |
| 8 | Seed one pilot school (no demo accounts in prod) | engineering | 2 h |
| 9 | Smoke test: login, lesson, quiz, guardian view | engineering | 2 h |
| 10 | Backup schedule + one restore drill | engineering | 2 h |
| 11 | Deploy authorisation, in writing | founder | — |

**Total: about two working days after the credentials exist.** Nothing here requires new code.

## 7. Verdict

| Classification | Earned? |
|---|---|
| Development-ready | Yes |
| Demo-ready | Yes, on a local or controlled host |
| Pilot-ready | **No** — no live host, no SMTP, no PG16 proof, no signed DPA |
| Production-ready | No |
| Commercially ready | No |
