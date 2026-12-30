# Elekeza — DEVELOPMENT & OPERATIONS

> **Authoritative engineering handbook.** Maintained set: see the root [`README.md`](../README.md).

## 1. Prerequisites

- Java 17 (JDK) — backend; Java 21 for local runs (Docker uses JDK 17 / JRE 17).
- Node 20+ — frontend.
- Python 3.11+ — AI service (`ai-elewa/venv` on Windows).
- Docker (optional) — PostgreSQL 16, Redis 7, backend, ai-service, frontend, nginx.

## 2. Repository structure

```text
Elekeza/
├── backend/        Kotlin/Spring Boot API
├── ai-elewa/        FastAPI AI service
├── frontend/       Next.js PWA (+ Capacitor Android shell, + e2e/, + docs/, + scripts/)
├── infrastructure/ nginx templates + TLS override
├── scripts/        db-backup.sh, db-restore-drill.sh, staging-gate.sh (+ lib/)
├── docs/           The eight-file maintained documentation set
├── e2e-evidence/   E2E screenshots / videos / logs / DB verifications
├── release-evidence/ release readiness evidence
├── artifacts/      audit artefacts, exhibition material
└── backups/        local DB dumps / stashes / mirrors (never pushed)
```

## 3. Environment configuration

- `.env.example` (root) — every integration variable, placeholders only; no real credentials committed.
- `ai-elewa/.env.example` — AI provider + internal secret.
- Backend profiles: `dev` (H2, mock AI, demo seed ON), `prod` / `docker` (Flyway-owned PG, demo seed OFF
  via `DEMO_SEED_ENABLED`).

Core backend env (prod fail-fast): `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`,
`AI_INTERNAL_SECRET`, `AI_SERVICE_URL`, `AI_CLIENT_TYPE`, `CORS_ALLOWED_ORIGINS`, `FRONTEND_URL`,
`SECURE_COOKIES`.

Frontend: `NEXT_PUBLIC_API_URL` (required at build time for production; enforced — build fails without
it).

AI: `AI_PROVIDER` (groq | openai | anthropic | google), `AI_API_KEY`, `AI_SERVICE_URL`,
`AI_CLIENT_TYPE`, `INTERNAL_SECRET` (must equal backend `AI_INTERNAL_SECRET`); fail-fast at boot on
non-real provider.

External providers default to safe in-memory mocks: `SMS_PROVIDER=mock`, `EMAIL_PROVIDER=mock`,
`STORAGE_PROVIDER=mock`, `FEES_MPESA_MODE=mock`.

## 4. Database setup

- PostgreSQL 16 (Docker `postgres:16-alpine`; local gate uses 5433).
- Flyway owns schema (`ddl-auto: validate` in prod — Hibernate boot fails on drift).
- Fresh-DB gate: Flyway V1–V23 (23/23 success) + Hibernate validate + health UP. Latest passing gate used PostgreSQL 15.17 (2026-12-19); PostgreSQL 16+ is not re-verified.
- Demo seed: `DEMO_SEED_ENABLED` (default OFF for prod/docker; ON for default/dev).

## 5. Service startup

| Service | Command | Port |
|---|---|---|
| Backend | `cd backend && ./gradlew bootRun --args='--spring.profiles.active=dev'` | 8085 (dev) / 8080 (prod-profile default) |
| Frontend | `cd frontend && npm install && npm run dev` | 3000 (dev) / 3100 (E2E) |
| AI service | `cd ai-elewa && ./venv/Scripts/python -m uvicorn main:app --port 8000` | 8000 (Docker) / 8001 (local) |
| Postgres | Docker `postgres:16-alpine` or local instance | 5432 (Docker) / 5433 (local gate) |
| Redis | Docker `redis:7-alpine` | 6379 (provisioned, not consumed by backend code) |
| nginx | Docker | 80 / 443 |

Backend local start via `backend/restart-local.sh` (prod profile, needs built JAR).

## 6. Ports and service dependencies

| Service | Local dev (this machine) | Docker compose | Notes |
|---|---|---|---|
| Frontend | :3000 (`next dev --webpack`) / :3105 (staging gate) | :3000 internal / :80 via nginx | `NEXT_PUBLIC_API_URL` → backend |
| Backend | :8080 (prod profile via `restart-local.sh`; `PORT` is honoured via `server.port: ${PORT:8080}`) | :9090 container / :8080 docker profile | prod profile defaults 8080 |
| ai-elewa | :8001 | :8000 internal | |
| PostgreSQL | :5433 (`elekeza_chain_scratch`) | :5432 | Flyway owns schema |
| Redis | foreign :6379 | :6379 | provisioned, unused by backend code |
| nginx | n/a | :80/:443 + TLS override | |

## 7. Test commands

| Suite | Command | Latest verified result |
|---|---|---|
| Backend (JUnit/Kotlin, H2 dev) | `cd backend && ./gradlew test --rerun-tasks` | **492/492, 0 failed/errors/skipped** (2026-12-30) |
| Frontend typecheck | `cd frontend && npm run type-check` (`tsc --noEmit`) | clean (2026-12-30) |
| Frontend unit (Vitest) | `cd frontend && npm test` | **101/101** (2026-12-30) |
| Frontend lint | `cd frontend && npm run lint` | clean at consolidation head (17 errors fixed in `302d32e`) |
| Frontend production build | `cd frontend && npm run build` (`next build --webpack`) | PASS — exit 0, 61 pages (2026-12-30) |
| E2E (Playwright) | `cd frontend && npm run test:e2e` | journeys + exam + offline + a11y + route-crawl; isolated ports |
| Journey scripts | `node frontend/scripts/product-closure/journey-*.mjs` | learner 22/22 · teacher 12/12 · guardian 10/10 · admin 9/9 · ai-down 2/2 |
| Acceptance journey | `bash frontend/scripts/product-closure/pilot-acceptance.sh` | **PASS** |
| AI service (pytest) | `cd ai-elewa && python -m pytest tests -m "not live and not live_full" --ignore=tests/test_edge_cases.py` (boot `uvicorn` on :8000 to include edge cases) | **574 passed, 58 deselected** (2026-12-30) |
| Migration gate | `bash scripts/staging-gate.sh` (fresh DB, prod profile) | **23/23 on PostgreSQL 15.17** (2026-12-19); PostgreSQL 16+ not re-run |
| Backup / restore | `scripts/db-backup.sh` + `scripts/db-restore-drill.sh` | drill **PASSED** (2026-12-19, PG 15.17) |
| Staging gate (one command) | `bash scripts/staging-gate.sh` | **GATE PASSED** (2026-12-19) |

**No fake passing:** a test passes only when actual behaviour is verified — page loads, button
existence, mock data, or a bare 200 do not count.

## 8. Build commands

```bash
# Backend
cd backend && ./gradlew bootJar     # build/libs/*.jar

# Frontend (production; NEXT_PUBLIC_API_URL required)
cd frontend && npm run build

# AI service
cd ai-elewa && docker build -t elekeza-ai .
```

## 9. Mobile / PWA packaging

- **Existing Android package:** `frontend/android/` Capacitor 8.4.1 shell (`appId com.elekeza.app`,
  `webDir: out`, `CAPACITOR_SERVER_URL` for hosted frontend, cleartext false). Release signing config
  added (`8232fd4`, v0.2.0, versionCode 2) with `frontend/android/elekeza.keystore`.
- **Build:** `cd frontend && npx cap build android` / `npx cap open android` / `npx cap run android`.
- **Fallback route:** installable PWA via `next-pwa` (Workbox; runtime caching NetworkFirst for
  content / quiz / progress / notifications / preferences). HTTPS required for remote installation.

## 10. Deployment process

- Docker Compose (local) · Render + Netlify (hosted) · `render.yaml` blueprint · `docker-compose.tls.yml`
  (opt-in TLS).
- `scripts/staging-gate.sh`: prod build → fresh PG → bootJar fail-fast env → `next start` → smoke.
- Deploy only when authorized; production profile: `DEMO_SEED_ENABLED` **unset**, `SECURE_COOKIES=true`,
  TLS via nginx, `pg_dump` backups + restore drill, rollback = previous image tag / commit.

## 11. Monitoring and logs

- Backend: `/actuator/health` (only exposed endpoint; `show-details: never`).
- AI: `/health` → `{"status":"ok"}`.
- Backend logs: do-not-log rule (no passwords / tokens / secrets / learner content).
- Sentry / Langfuse: optional, not configured (slots present).

## 12. Backups and recovery

- `scripts/db-backup.sh` (pg_dump -Fc, `pg_restore --list` verification, retention).
- `scripts/db-restore-drill.sh` (dump → disposable DB → verify → drop); **PASSED**.
- Local backups/mirrors live in `backups/` (never pushed).

## 13. Troubleshooting

| Symptom | Likely cause / fix |
|---|---|
| Boot fails with CORS error | set `CORS_ALLOWED_ORIGINS` (deliberate fail-fast) |
| 403 on POST via curl | fetch `/api/auth/csrf` first, send `X-XSRF-TOKEN` header from same cookie jar |
| `next build` refuses to start | `NEXT_PUBLIC_API_URL` unset in production (enforced) |
| Turbopack rejects BOM in globals.css | build uses `--webpack` scripts (already in package.json) |
| Gradle "file lock" on Windows | use project-local `GRADLE_USER_HOME=backend/.gradle-user` |
| Port conflicts | dev backend is 8085; E2E uses 8090/3100 via env overrides |

## 14. Common development workflows

- Schema change: add the next migration under `db/migration/` (current head is V23) — never edit an
  applied migration; verify with `bash scripts/staging-gate.sh`.
- AI config: backend `common/ai/*` + `ai-elewa/config.py`; prompts in `ai-elewa/prompts/`; 4-stage
  pipeline in `ai-elewa/pipeline/`.
- Integration config: `backend/src/main/resources/application-{dev,prod}.yaml` + `.env.example`;
  provider classes under `backend/common/`; M-Pesa in `backend/payments/`.
- Frontend API client: `frontend/src/lib/api/`; feature folders under `frontend/src/features/`.
