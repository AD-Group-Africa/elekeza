# Elekeza — Operations Manual

**Owner:** Engineering and the operator on the host. **Reviewed for:** Harrison Muturi, Founder and CEO.
**Last verified:** 2026-12-30, branch `consolidation/2026-11-19`.
**Use with:** [ENGINEERING](../engineering/ENGINEERING.md) and [PRODUCT](../product/PRODUCT.md).

## 1. Prerequisites

- JDK 17 for the backend build (JDK 21 works locally; the Docker image uses 17).
- Node.js 20 or newer for the frontend.
- Python 3.11 or newer for the AI service (a Windows virtual environment already exists at `ai-elewa/venv`).
- Docker Desktop only if you use the compose stack. PostgreSQL 16 is the target version.

## 2. Local development

```bash
# Backend on dev profile (H2 in PostgreSQL mode, mock AI, demo seed) -> http://localhost:8085
cd backend && ./gradlew bootRun --args='--spring.profiles.active=dev'

# Frontend -> http://localhost:3000 ; /api/* is rewritten to the backend
cd frontend && npm install && npm run dev

# AI service (needed only when AI_CLIENT_TYPE=real) -> http://localhost:8000
cd ai-elewa && ./venv/Scripts/python -m uvicorn main:app --port 8000
```

Demo accounts exist only on the dev profile:

| Role | Email | Password |
|---|---|---|
| Learner | `student@elekeza.app` | `student123` |
| Teacher | `teacher@elekeza.app` | `teacher123` |
| Guardian | `parent@elekeza.app` | `parent123` |
| School admin | `schooladmin@elekeza.app` | `schooladmin123` |
| Platform admin | `admin@elekeza.app` | `admin123` |

`superadmin@elekeza.app` is not seeded. Never enable the demo seed on a production database.

Synthetic learner data for import demos: `demo-data/synthetic-learners.csv` (fictional records only; see `demo-data/README.md`).

## 3. Configuration

Copy `.env.example` and `docs/operations/ELEKEZA_STAGING_ENV_TEMPLATE.env` for variable names. Never commit real values.

### Backend (production fails fast when required values are missing)

| Variable | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE=prod` | Production profile |
| `PORT` | HTTP port; `server.port: ${PORT:8080}` honours it |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | PostgreSQL connection |
| `JWT_SECRET` | Access-token signing key (32+ characters) |
| `AI_SERVICE_URL`, `AI_CLIENT_TYPE`, `AI_INTERNAL_SECRET`, `AI_TIMEOUT_SECONDS` | AI service connection and shared secret |
| `CORS_ALLOWED_ORIGINS`, `FRONTEND_URL` | Allowed browser origin and link base |
| `SECURE_COOKIES=true` | Secure cookies over HTTPS |
| `HSTS_ENABLED` | Set `true` only after HTTPS is confirmed on the final domain |
| `DEMO_SEED_ENABLED` | Leave unset or false on any real host |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `EMAIL_PROVIDER` | SMTP |
| `SMS_PROVIDER`, `AFRICA_TALKING_API_KEY`, `AFRICA_TALKING_USERNAME`, `AFRICA_TALKING_SENDER_ID`, `AFRICA_TALKING_DLR_SECRET` | SMS |
| `STORAGE_PROVIDER`, `CLOUDFLARE_R2_*`, `R2_ENDPOINT` | File storage (local disk is acceptable for one pilot host) |
| `MPESA_*`, `FEES_MPESA_MODE` | Daraja payments; mock by default |
| `USSD_ENABLED`, `USSD_SHARED_SECRET` | **New.** USSD callback; disabled and fail-closed until both are set |
| `SENTRY_DSN_BACKEND` | Reserved; SDK is not wired |

### Frontend and AI

- Frontend: `NEXT_PUBLIC_API_URL` is **required** at build time. The build fails without it. It must be the public origin, with no `/api` suffix.
- AI: `AI_PROVIDER` (`groq`, `openai`, `anthropic`, `google`), `AI_API_KEY`, `INTERNAL_SECRET` (must equal backend `AI_INTERNAL_SECRET`), optional `LANGFUSE_*` (not configured).
- Gateways: the M-Pesa callback URL and SMS delivery-report URL must be public HTTPS in a live setup. The USSD callback URL is `https://<host>/api/ussd/callback`.

## 4. Build and test commands

```bash
# Backend tests and JAR
cd backend && ./gradlew test --rerun-tasks && ./gradlew bootJar

# Frontend checks and build
cd frontend && npm run type-check && npm test && NEXT_PUBLIC_API_URL=http://localhost:8085 npm run build

# Browser journeys (starts its own backend JAR on 8090 and Next dev on 3100)
cd frontend && npm run test:e2e

# AI offline suite
cd ai-elewa && ./venv/Scripts/python -m pytest tests -m "not live and not live_full" --ignore=tests/test_edge_cases.py

# One-command release gate (fresh PostgreSQL database, prod profile, smoke checks)
bash scripts/staging-gate.sh

# Backup and restore drill
bash scripts/db-backup.sh
bash scripts/db-restore-drill.sh
```

Do not run `pytest -m "not live"` alone: it overrides the default marker and enables provider-dependent tests. Boot the AI service before running `tests/test_edge_cases.py`.

## 5. Database and migrations

- Flyway owns the schema. `ddl-auto: validate` in production fails boot on drift.
- Fresh database: run the backend once on the prod profile with a clean database and confirm all 23 migrations applied and `users = 0`.
- Verify with `bash scripts/staging-gate.sh --keep-db`, then drop the gate database when done.
- Never edit an applied migration. Ship `V24__...` forward. Roll back code by redeploying the previous build; roll back data only from a verified backup into a new database.
- Restore drill: dump, restore into a disposable database, verify Flyway history and log in, then drop the restored database.

## 6. Deployment

No deployment has been executed from this tree. Do not deploy without founder authorisation.

### Docker Compose (single host)

`docker-compose.yml` defines PostgreSQL 16, Redis (unused by code), backend, AI service, frontend and nginx. `docker-compose.tls.yml` adds TLS and HTTP-to-HTTPS redirect. The Docker daemon was down during this pass, so image builds, compose startup, health checks and TLS were **not** verified.

### Render + Netlify

- `render.yaml` defines the backend (prod profile) and AI web service.
- `frontend/netlify.toml` builds the Next.js app; set `NEXT_PUBLIC_API_URL` to the public backend origin.
- Required host values: PostgreSQL 16+ URL and credentials, JWT secret, AI internal secret, CORS origin, frontend URL, SMTP and any provider credentials, `SECURE_COOKIES=true`, `DEMO_SEED_ENABLED` unset, `HSTS_ENABLED=true` only after HTTPS is confirmed.
- Render's starter tier sleeps. Add the keep-alive cron before demonstrating the tutor.

### Pre-deployment checklist

1. Founder approves the commit and the host.
2. Fresh PostgreSQL 16+ database passes all migrations and Hibernate validate.
3. Health check returns UP; `/login` loads; CORS accepts only the real origin.
4. One real password reset completes through SMTP (pilot requirement).
5. Backups are scheduled with an offsite copy and one restore drill is recorded.
6. TLS certificate is valid; secure cookies are on; HSTS is on only after the check.
7. Demo seed is off and no demo account can log in.
8. Named incident and support contacts are recorded.

## 7. Monitoring and logs

- Backend health: `GET /actuator/health` (the only exposed actuator endpoint; details never shown). AI health: `GET /health`.
- Backend logs carry a request ID from the correlation filter. Do not log passwords, tokens, secrets or learner content.
- Platform-admin screens show integration health, delivery records, backup status and orphaned uploads.
- **Not present:** Sentry, Langfuse, Prometheus, alerting, central security event log. This is a known gap before a real school pilot.

## 8. Backup and recovery

- `scripts/db-backup.sh` runs `pg_dump -Fc`, checks the dump with `pg_restore --list` and applies retention.
- `scripts/db-restore-drill.sh` restores into a disposable database, verifies tables, constraints and Flyway history, and drops the copy.
- The last recorded drill passed on PostgreSQL 15.17 (2026-12-19): 62 tables, 592 constraints, 93 foreign keys, 23/23 migrations, health 200.
- For a pilot host: schedule the backup, copy the dump to offsite storage, encrypt it, and run the restore drill monthly.

## 9. Release procedure and rollback

1. Work on a branch. Run the backend, frontend, AI and browser checks.
2. Run the staging gate against a fresh database.
3. Record results in `release-evidence/` and update [ENGINEERING §6](../engineering/ENGINEERING.md).
4. Get founder approval. Do not merge to `main` or deploy without it.
5. Tag the release commit on the approved branch.
6. Deploy from the tag.

Rollback: redeploy the previous tag or image. The database rolls forward only; use a verified backup restore into a new database if data repair is needed.

## 10. USSD activation procedure (new)

The callback is implemented and tested with unit tests. It is **not** connected to any telecom provider.

1. Contract a USSD aggregator (for example Africa's Talking, or a mobile-network aggregator for a short code). This is a commercial decision for the founder.
2. Write a small adapter for the provider's callback format (usually form-urlencoded fields) that calls `POST /api/ussd/callback` with JSON and the `X-Ussd-Secret` header, and returns `CON`/`END` text unchanged.
3. Set `USSD_ENABLED=true` and a long random `USSD_SHARED_SECRET` on the host. Never put the secret in the repository.
4. Ensure learner accounts carry a phone number in any Kenyan format; the menu matches the last 9 digits.
5. Register the public HTTPS callback URL with the aggregator.
6. Sandbox test: dial the short code, choose `1` for a learner with completed lessons, check the persisted count and average score, then test an unknown number, a deactivated account and an invalid choice. Confirm the endpoint returns 503 when disabled and 401 without the secret.
7. Log only the session outcome; do not log phone numbers or learner names.

Limits: the menu is stateless and short. It does not write data, send SMS or replace the web app. A shared phone number is refused. A production launch needs a privacy review of the USSD channel and the aggregator contract.

## 11. Troubleshooting

| Symptom | Likely cause and fix |
|---|---|
| Backend exits on start with a missing property | Set the required env var (`DB_*`, `JWT_SECRET`, `AI_INTERNAL_SECRET`, `CORS_ALLOWED_ORIGINS`, `FRONTEND_URL`). Fail-fast is deliberate. |
| Production profile refuses to start with a mock provider | `ProductionSafetyGuard` requires real AI, email, SMS, storage providers and live M-Pesa on prod. Configure credentials or use the dev profile locally. |
| Frontend build fails on `NEXT_PUBLIC_API_URL` | Set it to the public backend origin before `npm run build`. |
| 403 on a POST from curl | Fetch `/api/auth/csrf` with a cookie jar and send `X-XSRF-TOKEN` matching the `XSRF-TOKEN` cookie. |
| Password reset mail never arrives | SMTP is unconfigured or `EMAIL_PROVIDER=mock`. Configure `MAIL_*` and verify with the forgot-password flow. |
| USSD returns 503 | `USSD_ENABLED` is false or `USSD_SHARED_SECRET` is blank. Set both on the host. |
| USSD returns 401 | The adapter is not sending the matching `X-Ussd-Secret`. |
| AI upload saves raw text with `adapted: false` | The AI service is down, the key is wrong, or the provider failed. This is an honest fallback, not data loss. |
| Gradle file lock on Windows | Use the project-local Gradle home or stop the other Gradle process. |
| Port already in use | Dev backend uses 8085; E2E uses 8090 and 3100; override with env vars or `--server.port`. |
