# Elekeza Infrastructure Verification Report

**Date:** 2026-12-19
**Repository:** `consolidation/2026-11-19` @ `6247791e8feda831bea3ca77f6cbdfc50d2bb37d`

---

## 1. PostgreSQL

### 1.1 Available versions

| Version | Binaries | Data | Status |
|---|---|---|---|
| 15.17 | ✅ Installed | ✅ Running | Verified |
| 16 | ❌ Not installed | ❌ | Not available |
| 17 | ❌ Not installed (data only) | ✅ Data dir exists | Partially installed |

### 1.2 Staging gate (PG15.17)

- **Result:** PASSED
- **Migrations:** 23/23 applied, v23, 0 failed
- **Backend health:** 200
- **Frontend /login:** 200
- **Synthetic auth flow:** register 201 → login 200 → /api/auth/me 200 STUDENT → /api/deadlines 200 → anonymous /api/guardian/schedule 401
- **Demo admin accounts:** 0 in fresh gate database
- **Evidence:** `staging-gate.log`

### 1.3 Target PostgreSQL 16+

- **Status:** NOT VERIFIED
- **Blocker:** PG17 installed without binaries; PG16 not available; Docker daemon down
- **Recommendation:** Install PG16+ binaries or use Docker when available; re-run staging gate

### 1.4 Schema compatibility

- **Hibernate validate:** PASS (prod profile, staging gate)
- **Foreign keys:** 93 verified (restore drill)
- **Constraints:** 592 verified (restore drill)
- **Indexes:** Verified by staging gate (V20 county_code index)
- **Tenant identifiers:** Present in all relevant tables

---

## 2. Docker

### 2.1 Client

- **Version:** Docker 29.2.1 (build a5c7197)
- **Status:** Client available

### 2.2 Daemon

- **Status:** NOT RUNNING
- **Error:** "failed to connect to the docker API at npipe:////./pipe/docker_engine; check if the path is correct and if the daemon is running: open //./pipe/docker_engine; The system cannot find the file specified."
- **Blocker:** Docker Desktop daemon not started

### 2.3 Image builds

- **Backend:** NOT TESTED
- **Frontend:** NOT TESTED
- **AI:** NOT TESTED
- **Verdict:** Container readiness NOT CLAIMED

### 2.4 Compose

- **File:** `docker-compose.yml` reviewed (postgres 16-alpine, redis 7-alpine, backend, AI, frontend, nginx, health checks, log rotation)
- **TLS overlay:** `docker-compose.tls.yml` reviewed
- **Status:** NOT TESTED (daemon down)

---

## 3. Backend runtime

- **JAR:** `backend/build/libs/elekeza-backend-0.0.1-SNAPSHOT.jar` (97 MB)
- **Build:** `./gradlew clean build -x test` succeeds
- **Boot (dev profile):** Verified (local)
- **Boot (prod profile):** Verified (staging gate, PG15.17)
- **Actuator health:** 200 (database component healthy)
- **Port:** Configurable via `PORT` env var (default 8080)
- **ProductionSafetyGuard:** Enforces non-mock AI/SMS/email/storage and live M-Pesa on prod

---

## 4. AI service runtime

- **Framework:** FastAPI (Python)
- **Provider:** Groq (qwen/qwen3.8-27b)
- **Health endpoint:** `/health` → 200
- **Live smoke:** 3 passed (health, simplify, quiz) — 20.72s
- **Backend→AI roundtrip:** Adapted lesson+quiz, tutor provider/fallback/audit verified
- **OCR:** Tesseract installed in Dockerfile
- **Non-root user:** Configured in Dockerfile

---

## 5. Frontend runtime

- **Framework:** Next.js 16.4.6 (webpack build)
- **Build:** exit 0; 61 static pages; PWA service worker generated
- **TypeScript:** `tsc --noEmit` exit 0
- **Unit tests:** 101/101 Vitest passed
- **Browser tests:** 52/52 Playwright passed (17.9 min)
- **Non-root:** Dockerfile runs as node user
- **API URL:** Required at build time (`NEXT_PUBLIC_API_URL`)

---

## 6. Backup and restore

- **Backup script:** `scripts/backup-database.sh` — pg_dump -Fc, sha256, optional AES-256, offsite copy, rclone, retention
- **Restore script:** `scripts/restore-database.sh` — checksum verify, refuses existing DB, decrypt, restore, verify tables/Flyway
- **Self-test:** PASS (62 tables, 592 constraints, 93 FKs, Flyway 23/23, restored-DB health 200, overwrite guard verified)
- **PG version of drill:** PG15.17
- **Gaps:** No automated schedule, no PITR/WAL, no named owner, no offsite storage configured, no measured RTO on production data size

---

## 7. Environment configuration

### 7.1 Production env vars (verified present in config)

- `SPRING_PROFILES_ACTIVE=prod`, `PORT`, `DB_URL`, `DB_USER`, `DB_PASSWORD`
- `AI_SERVICE_URL`, `AI_INTERNAL_SECRET`, `AI_CLIENT_TYPE=real`
- `FEES_MPESA_MODE=live`, `DEMO_SEED_ENABLED=FALSE`
- `JWT_SECRET`, `SECURE_COOKIES=true`, `HSTS_ENABLED=true`
- `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS`
- `UPLOAD_DIR`, `MAX_UPLOAD_BYTES`

### 7.2 Missing env vars (no values in any env file)

- `AFRICA_TALKING_API_KEY`, `AFRICA_TALKING_USERNAME`, `AFRICA_TALKING_SENDER_ID`
- `CLOUDFLARE_R2_ACCOUNT_ID`, `CLOUDFLARE_R2_BUCKET_NAME`, `CLOUDFLARE_R2_ACCESS_KEY_ID`, `CLOUDFLARE_R2_SECRET_ACCESS_KEY`, `R2_ENDPOINT`
- `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`
- `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, `MPESA_PASSKEY`, `MPESA_SHORTCODE`, `MPESA_CALLBACK_URL`
- `BACKUP_ENCRYPTION_KEY_FILE`, `BACKUP_OFFSITE_DIR`, `BACKUP_OFFSITE_REMOTE`
- `LANGFUSE_PUBLIC_KEY`, `LANGFUSE_SECRET_KEY`, `LANGFUSE_HOST`
- `SENTRY_DSN`, `NEXT_PUBLIC_SENTRY_DSN`

### 7.3 Proxy/TLS

- **Nginx:** Security headers configured (CSP, HSTS, X-Frame-Options, etc.)
- **TLS overlay:** `docker-compose.tls.yml` exists but not tested
- **HSTS:** Configurable via `HSTS_ENABLED`
- **Secure cookies:** Configurable via `SECURE_COOKIES`

---

## 8. Health checks

| Service | Endpoint | Status |
|---|---|---|
| Backend | `/actuator/health` | 200 (verified) |
| AI service | `/health` | 200 (verified) |
| Frontend | `/login` | 200 (verified) |
| Database | Actuator DB component | Healthy (verified) |

---

## 9. Summary

| Component | Status |
|---|---|
| Backend (dev + prod profile) | VERIFIED |
| Frontend (build + tests) | VERIFIED |
| AI service (live + offline) | VERIFIED |
| PostgreSQL 15.17 (staging gate) | VERIFIED |
| PostgreSQL 16+ | BLOCKED |
| Docker builds | BLOCKED |
| Docker Compose | BLOCKED |
| TLS/HTTPS | NOT TESTED |
| Backup/restore (PG15) | VERIFIED |
| Monitoring/alerting | NOT CONFIGURED |

---

*Phase IV infrastructure verification report — 2026-12-19. Evidence-based. No fabricated results.*
