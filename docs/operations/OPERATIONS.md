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
| `PLATFORM_ADMIN_EMAIL`, `PLATFORM_ADMIN_INITIAL_PASSWORD` | First platform admin on an empty database; remove after first sign-in (section 12) |
| `TEMP_PASSWORD_TTL_DAYS` | Days before an unused temporary password stops working (default 14) |
| `LEARNER_CONSENT_REQUIRED` | Blocks learners until a guardian consents; `true` by default in production |
| `SECURITY_ALERT_EMAIL` | Where security alerts are emailed; blank means log lines only (section 7) |
| `MFA_ENCRYPTION_KEY` | Encrypts two-step sign-in secrets; keep it unchanged (section 12) |
| `USSD_ENABLED`, `USSD_SHARED_SECRET` | **New.** USSD callback; disabled and fail-closed until both are set |
| `SENTRY_DSN_BACKEND` | Reserved; SDK is not wired |

### Frontend and AI

- Frontend: `NEXT_PUBLIC_API_URL` is **required** at build time. The build fails without it. It must be the public origin, with no `/api` suffix.
- AI: `AI_PROVIDER` (`groq`, `openai`, `anthropic`, `google`), `AI_API_KEY`, `INTERNAL_SECRET` (must equal backend `AI_INTERNAL_SECRET`), optional `LANGFUSE_*` (not configured).
- AI, optional: `AI_BACKUP_PROVIDER`, `AI_BACKUP_API_KEY`, `AI_BACKUP_MODEL` and `EMBEDDING_API_KEY`, `EMBEDDING_MODEL`, `EMBEDDING_BASE_URL` (section 13). Backend: `LESSON_SEARCH_MIN_SIMILARITY` (default 0.45).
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
- Fresh database: run the backend once on the prod profile with a clean database and confirm all 28 migrations applied and `users = 0` (or 1 when `PLATFORM_ADMIN_*` is set).
- Verify with `bash scripts/staging-gate.sh --keep-db`, then drop the gate database when done.
- The two lesson-search tables are created by the backend at startup, not by Flyway, so a database without `pgvector` still starts. They hold only copies and can be dropped.
- The database image is now `pgvector/pgvector:pg16`. It uses another C library than `postgres:16-alpine`, so do not reuse a data volume made with the old image: dump and restore instead.
- `V28__lesson_review.sql` records that a teacher checked a lesson. Lessons already assigned or in the home library count as checked; the rest must be checked before they can be assigned.
- Learning-support signals are worked out daily at 06:00 Nairobi time by `SupportSignalJob`, and when a teacher opens the page.
- Scanned PDFs (up to 20 pages) are read by Tesseract on the AI service's machine. Without it, the teacher is told that the file could not be read.
- Never edit an applied migration. Ship `V29__...` forward. Roll back code by redeploying the previous build; roll back data only from a verified backup into a new database.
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
- Security events are written by the `security` logger as `event=... userId=... ip=...`. When one kind spikes within 10 minutes, an `alert=...` line is logged and one email goes to `SECURITY_ALERT_EMAIL`, at most once an hour per kind:

| Event | Alert at |
|---|---|
| `LOGIN_FAILED` | 30 |
| `RATE_LIMITED` | 10 |
| `MFA_FAILED` (right password, wrong code) | 5 |
| `ACCESS_DENIED` | 40 |

  Counts are kept in memory per server process and reset on restart. They need a shared store before running more than one instance.
- **Not present:** Sentry, Prometheus, uptime alerting, a log store outside the host.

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

## 12. Accounts, consent and erasure

### First platform admin (new database only)

New schools stay pending until a platform admin approves them, and no API can create a platform admin.

1. Set `PLATFORM_ADMIN_EMAIL` and `PLATFORM_ADMIN_INITIAL_PASSWORD` (14 or more characters) on the backend and start it.
2. Sign in with them and choose a new password when asked.
3. Remove both variables. They are ignored while an active platform admin exists.

### Someone cannot sign in

| Who | What the school admin does |
|---|---|
| Learner | Learners → open the learner → **New temporary password** |
| Guardian or teacher | Staff Accounts → **Email reset link**, or **New temporary password** if they have no email |
| Another school admin | Staff Accounts → **Email reset link** only |

A temporary password is shown once, signs the person out everywhere, and must be replaced at the next sign-in.

### Two-step sign-in for platform admins

- Turn it on under Profile → **Two-step Sign-in**. It is optional, so check that every platform admin has done it before the pilot.
- Each admin gets 8 recovery codes, shown once. Each works once in place of the app's code.
- If the phone and all recovery codes are lost, or `MFA_ENCRYPTION_KEY` changed, confirm who is asking, then run:
  `UPDATE users SET totp_enabled = FALSE, totp_secret = NULL, totp_last_step = NULL WHERE email = '...';`
  The admin sets it up again at the next sign-in.
- With `MFA_ENCRYPTION_KEY` blank, `JWT_SECRET` is used, so changing `JWT_SECRET` then has the same effect.

### Recording a support need

Staff set it when adding a learner, in the CSV file, or later under the learner's record → **Support need**. It selects the AI
writing style and the learner's starting screen. A learner's choice during setup is used only when the school recorded none.
Learners added by hand before this version have no need recorded: check them once.

### Correcting an AI lesson

Lessons → **Edit** lets the teacher who created a lesson change its text, key words and quiz answers. The quiz locks once a learner opens it.

### Guardian consent

- A learner cannot use learning features until a currently linked guardian agrees. They see a waiting page.
- A guardian agrees under Privacy & data. For a signed paper form, the school admin opens the learner and uses
  **Record signed consent**, saying where the form is kept. The guardian is told.
- If any linked guardian withdraws, the learner is blocked at once, even if another guardian agreed.
- A learner who signs up without a school has no linked guardian, so they stay blocked in production.
- The gate covers the learner's own use. Attendance, fees and staff records continue without it.
- The consent wording is in `ConsentService.POLICY_TEXT`. Change `POLICY_VERSION` with it. **Counsel has not approved it.**

### What erasure leaves behind

A learner cannot erase their own account. The school admin does it, or a platform admin.

Erasure deletes support needs, preferences, staff notes, messages and contact details, and blanks written answers and
attendance notes. It does **not** remove:

- payment records, including M-Pesa phone numbers;
- audit logs, which are deleted after 90 days;
- messages other people received that mention the learner by name, which are deleted after 365 days;
- copies in database backups, which last as long as the backup retention period.

## 13. AI: backup provider and lesson search

### Backup AI

- Set `AI_BACKUP_PROVIDER` and `AI_BACKUP_API_KEY` on the AI service and restart it. It then takes over by itself.
- The main provider gets one try per request, up to 25 seconds. After 3 failures in a row it is skipped for a minute.
- Requests answered by the backup are marked `fallback` in the AI usage records.
- Use a different company from the main one. Google cannot be both.
- `qwen/qwen3.8-27b`, the main Groq model, is a preview model on Groq and can be withdrawn at short notice.
- To test it, set a wrong `AI_API_KEY` on a staging host and ask the tutor a question.

### Lesson search by meaning (RAG)

- It turns itself on when the AI service has `EMBEDDING_API_KEY` and the database has `pgvector`. The backend log says `Lesson search by meaning is on`. Restart the backend after adding `pgvector`.
- To stop it, remove the key and restart the AI service. It is off within 10 minutes, or at once if the backend is restarted too.
- Up to 10 lessons a minute are indexed in the background. Corrected lessons are indexed again.
- The tutor adds passages from up to 3 related lessons the learner may already open. This uses stored data and makes no extra AI call. The search box makes one call per search, at most 20 a minute per person.
- Without it, the tutor uses the open lesson only and the search box matches words.
- Never sent for embedding: quiz questions and answers, names, or support needs. Emails and phone numbers are removed from what people type into search.
- Tune `LESSON_SEARCH_MIN_SIMILARITY` on real English and Kiswahili lessons before the pilot.

### What the guardrails do

A tutor reply is replaced by the built-in explanation if it has a link, email or phone number that is not in the lesson,
tells the learner they have a condition, or is far too long. These are simple rules, not a full child-safety filter:
review real replies before the pilot.

## 14. Android test app

The app is a frame around the website. It holds no lessons and needs a running Elekeza server.

**Get it:** the repository's Releases page, `Elekeza-test.apk`. It is rebuilt after every push to `main`; its notes say whether it passed on an emulator. It is for testing only: it is not signed for the Play Store and it allows http.

**Try it with a laptop on the same Wi-Fi:**

```bash
# terminal 1
cd backend && ./gradlew bootRun --args='--spring.profiles.active=dev'
# terminal 2 (a production build is much faster on a phone than `npm run dev`)
cd frontend && npm install
export NEXT_PUBLIC_API_URL=http://localhost:8085      # PowerShell: $env:NEXT_PUBLIC_API_URL="http://localhost:8085"
npm run build && npm start
```

1. Find the laptop's address: `ipconfig` on Windows, `ip addr` on Linux, `ipconfig getifaddr en0` on a Mac. It looks like `192.168.x.x`.
2. Allow port 3000 through the laptop's firewall when it asks.
3. Open the app on the phone, type that address and press **Open Elekeza**.

- Offline use does not work over a laptop's http address, because browsers allow it only on https. Test it on a hosted https server.
- Teachers and school staff should use a browser: file downloads and printing do not work in the app.
- An update may need the old app removed first, because each test build is signed with a new key.

**A build for one hosted server:** set `CAPACITOR_SERVER_URL=https://...` before `npx cap sync android`. For the Play Store, also create `android/keystore.properties` and run `./gradlew bundleRelease`. Keep that key safe: without it the app can never be updated.

## 15. Subscriptions paid by M-Pesa

This is money paid **to Elekeza**. School fees paid by parents (sections above and the Finance page) are separate.

| Plan | Price | Covers |
|---|---|---|
| Small school | KES 18,000 a term | up to 60 learners |
| Medium school | KES 40,000 a term | up to 200 learners |
| Large school | KES 80,000 a term | up to 500 learners, then KES 160 each |
| Family | KES 300 a month or KES 1,000 a term | one child without a school |

A term is 4 months. The school's price follows its number of active learners. Change prices under **Platform > Plans and payments**; no new code is needed.

**What happens over time**

- A school that never had a plan can use everything. To start the clock, set its last covered day under **Plans and payments**, for example the end of the pilot.
- The school's administrators are reminded 14 and 3 days before the end, when it ends, a week later, and when new lessons stop. Reminders go out at 08:00 Nairobi time, in the app and by email.
- Everything works for 14 days after the end. Then new lessons cannot be uploaded. Existing lessons, progress and records stay open.

**Settings** (server environment only; never in code, chat or the repository)

| Name | Sandbox | Live |
|---|---|---|
| `FEES_MPESA_MODE` | `live` | `live` |
| `MPESA_ENVIRONMENT` | `sandbox` | `production` |
| `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, `MPESA_PASSKEY` | from the sandbox app | from the live app |
| `MPESA_SHORTCODE` | `174379` | your paybill |
| `MPESA_CALLBACK_URL` | `https://<public address>/api/payments/callback` | the same, on the live address |

- `FEES_MPESA_MODE=mock` is practice mode: no prompt is sent and no money moves. On a developer's computer the page then shows a button that pretends the payment went through.
- Safaricom must be able to reach the callback address, so `localhost` does not work with `live` mode.
- School fees use the same M-Pesa settings. With live keys, fees paid in the app arrive in the same paybill. Do not offer that until each school can use its own.

**A payment that needs a person** appears under the platform's payment review list as `SUBSCRIPTION_NOT_MATCHED` or `SUBSCRIPTION_PAID_TWICE`. No time was added for it. Check it with Safaricom, then set the date by hand or refund it.

**The Family plan is off** until `FAMILY_PLAN_ENABLED=true`. First add lessons from a platform administrator account, have a teacher check them, and tick them under **Home lesson library**. Switching it on shows parent sign-up, "Add my child" and the plan page.
