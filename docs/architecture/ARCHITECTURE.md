# Elekeza — Architecture

**Owner:** Engineering. **Reviewed for:** Harrison Muturi, Founder and CEO.
**Last verified:** 2026-12-30, branch `consolidation/2026-11-19`.
**Source of truth:** the code on this branch. Where this document and the code disagree, the code wins and this document is corrected.

## 1. System shape

Elekeza is a **modular monolith in one repository with three deployables**. There are no microservices.

```text
 Phone / tablet / desktop browser, or Capacitor Android shell
                |
                | HTTPS
                v
   Next.js 16 frontend (App Router, React 19, TypeScript, PWA)
                |
                | same-origin /api/* rewrite (next.config.ts)
                v
   Spring Boot 3.2 backend (Kotlin), default port 8080 (PORT honoured)
                |
                | SQL (HikariCP, Flyway V1-V23, Hibernate validate)
                v
       PostgreSQL (target 16+; local tests use H2 in PostgreSQL mode)
                |
                | HTTP + X-Internal-Key shared secret (fail-closed)
                v
   FastAPI AI service (Python, port 8000) -> one LLM provider
                                        or deterministic mock provider
```

External callbacks enter the backend directly: M-Pesa (`/api/payments/callback`), SMS delivery reports (`/api/sms/delivery-report`) and the USSD gateway (`/api/ussd/callback`).

## 2. Services and responsibilities

| Service | Folder | Responsibility | State |
|---|---|---|---|
| Frontend | `frontend/` | Learner, teacher, guardian, school-admin and platform-admin interfaces; PWA service worker; Capacitor shell | Implemented, builds, 101 unit tests, browser suite exists |
| Backend | `backend/` | Auth, roles, tenancy, learning, assessments, school operations, finance, privacy, admin APIs, provider adapters | Implemented, unit/integration suite on H2 |
| AI service | `ai-elewa/` | Lesson simplification pipeline, quiz generation, tutor support, OCR path, usage metadata | Implemented, offline tests pass, fail-closed |
| Database | PostgreSQL | System of record; schema owned by Flyway | Verified on PostgreSQL 15.17; 16+ gate open |
| Reverse proxy | `infrastructure/` | nginx TLS templates and HTTP-to-HTTPS redirect | Config present; no live deployment executed |
| Redis | `docker-compose.yml` | Provisioned for future cache and shared rate limiting | **Not used by backend code** |

## 3. Technology stack (from the build files)

| Layer | Technology |
|---|---|
| Frontend | Next.js 16.4.6 (webpack builds), React 19.2.3, TypeScript 5, Tailwind CSS 3, TanStack Query 5, axios 1.20, recharts 3, `next-pwa` 5.6 (Workbox), Capacitor 8.4.1 |
| Backend | Kotlin 1.9.23, Spring Boot 3.2.4, Java 17 target, Spring Security, Spring Data JPA, Flyway 11.20.3, PostgreSQL JDBC 42.7.14, JJWT 0.12.5, Bucket4j 8.0.1, PDFBox 3.0.2, Apache POI 5.2.5, OpenCSV 5.9, AWS S3 SDK 2.25.60 (R2), spring-boot-starter-mail, actuator, webflux (AI client), logstash-logback-encoder 7.4 |
| AI service | Python, FastAPI 0.115, httpx, 4-stage pipeline, providers Groq / OpenAI / Anthropic / Google, plus a deterministic mock provider |
| Database | PostgreSQL 16+ target; H2 in PostgreSQL mode for dev and tests |
| CI | GitHub Actions: backend, frontend, e2e, ai-elewa jobs |
| Deploy targets | `render.yaml` (backend + AI), `frontend/netlify.toml`, `docker-compose.yml`, `docker-compose.tls.yml` |

## 4. Repository layout

```text
backend/           Kotlin / Spring Boot API (src/main/kotlin/com/elekeza/backend/<domain>)
ai-elewa/          FastAPI AI service, prompts, pipeline, tests
frontend/          Next.js app, feature folders, PWA, Capacitor shell, e2e tests
infrastructure/    nginx templates, TLS override
scripts/           backup, restore drill, staging gate, audit helpers
docs/              This maintained documentation set and the archive
demo-data/         Synthetic learner CSV and its instructions
release-evidence/  Test and release logs (not documentation)
e2e-evidence/      Recorded browser and API evidence
artifacts/         Audit artefacts, exhibition material
backups/           Local database dumps and mirrors (never pushed)
```

`backend/`, `frontend/` and `ai-elewa/` stay at the root because every deployment file, script, CI job and the Android project reference those paths.

## 5. Database architecture

- **Ownership:** Flyway owns the schema. Production uses `spring.jpa.hibernate.ddl-auto: validate`; a mismatch stops boot. Migrations are append-only: never edit an applied file, ship `V24+`.
- **History:** V1 baseline, V2 gated demo seed, V3 quiz answers, V4 support/interventions/deadlines, V5 raw content text, V6 notification links, V7 personalization, V8 exams, V9 exam marking, V10 attendance, V11 school fees, V12 assignments, V13 pilot completion, V14 curriculum hierarchy, V15 devices/regions/billing, V16 demo admin fix, V17 messaging sender, V18 payment integrity, V19 feature flag overrides, V20 deadline county scope, V21 privacy consent/erasure/retention, V22 learner grade level, V23 SMS/email delivery, AI usage, platform-admin fields and reconciliation.
- **Tenancy:** most domain rows carry `institution_id`. `users.institution_id` is a deliberate soft reference with no foreign key; services enforce isolation and tests cover cross-tenant access. Platform `ADMIN` is cross-institution; `SCHOOL_ADMIN` is always scoped to its own institution.
- **Identity:** `users` is the identity root for modern domains. Legacy `learners` / `guardians` tables remain as documented debt.
- **Learning records:** `lesson_progress` (one per user and content), `quiz_attempts` and `quiz_answers` (server-scored), `assignment_submissions`, `exam` tables, attendance and finance tables.
- **Privacy:** `consent_records` is append-only (withdrawal sets `withdrawn_at`); `data_erasure_log` holds counts and reasons only; `retention_runs` records each sweep. Erasure anonymises the account row and keeps anonymised academic records.
- **Integrity:** unique attempt per user and quiz; attendance unique per class and day; M-Pesa transactions idempotent on callback and amount-bound; answer keys never returned during an attempt; DTOs limit exposed fields.
- **Seed safety:** `V2__seed_demo.sql` runs only when `DEMO_SEED_ENABLED` is on. A guard refuses demo seeding outside dev/test. Production boots with zero users.
- **Backup:** `scripts/db-backup.sh` and `scripts/db-restore-drill.sh`; restore drill verified on PostgreSQL 15.17 (2026-12-19).

## 6. Service communication and authentication

1. **Browser to frontend:** Next.js serves pages. Production frontend calls the backend at the public origin given in `NEXT_PUBLIC_API_URL`; in dev, `/api/*` is rewritten to the backend.
2. **Login:** `POST /api/auth/login` sets `elekeza_access` (JWT, 15 min, httpOnly, SameSite=Lax) and `elekeza_refresh` (opaque, hashed in the database, 7 days, httpOnly, SameSite=Strict). `Secure` follows `SECURE_COOKIES`, true in production.
3. **Every request:** `JwtAuthFilter` reads the cookie or Bearer token, loads the active user, and sets the role authority. Deactivated users lose access on the next request.
4. **Refresh:** opaque token rotation on use; reuse of a rotated or revoked token returns 401.
5. **CSRF:** double-submit cookie (`XSRF-TOKEN` plus `X-XSRF-TOKEN`) on mutating requests. Exempt calls are login, register, refresh, csrf, forgot/reset password, the M-Pesa callback, the SMS delivery report and the USSD callback.
6. **Backend to AI:** `X-Internal-Key`, constant-time comparison. An empty `INTERNAL_SECRET` authenticates nothing. The backend fails fast if its AI secret is missing outside dev.
7. **Gateway callbacks:** M-Pesa and SMS validate their own payload and state rules; the USSD callback requires `X-Ussd-Secret` and is disabled and fail-closed until configured (see ENGINEERING §8).

## 7. Security boundaries

| Boundary | Control |
|---|---|
| Public internet | Auth, waitlist, health, read-only billing/country catalogs, the three gateway callbacks. Everything else needs a session. |
| Roles | `STUDENT`, `TEACHER`, `GUARDIAN`, `SCHOOL_ADMIN`, `ADMIN`. Rules apply at the filter and with `@PreAuthorize` and object checks. |
| Tenant isolation | Server-side checks on institution, class, guardian link and content ownership. Cross-tenant IDOR matrices and guardian revocation tests exist. |
| Guardian access | `GuardianAccessService` reads persisted `guardian_links` state on each request. Revocation or expiry closes every ward endpoint without a new login. |
| CSRF and CORS | Double-submit CSRF; explicit origin allowlist, wildcard refused at boot. |
| Headers | `frame-ancestors 'none'`, `referrer-policy: no-referrer`, nosniff, Deny frame options, Permissions-Policy denying camera, microphone and location; HSTS optional via `HSTS_ENABLED` on a verified HTTPS host. |
| Uploads | 10 MB cap, extension allowlist plus declared type, flattened UUID storage names, content access guard. |
| Rate limiting | Login 5 attempts per 60 s per email and IP (in-process Bucket4j). Multi-instance needs Redis. |
| Secrets | Environment only; `.env*` ignored; templates contain placeholders only. One provider key is exposed in older Git history and must be rotated (see SECURITY section in ENGINEERING). |
| Child data | No clinical claims; support needs are never treated as diagnoses; AI requests carry minimal context; no vendor training or advertising use. Legal compliance is not claimed. |

## 8. Main data flows

**Learner loop:** login → learner home → lesson (presented with the learner's accessibility profile) → quiz scored on the server → `lesson_progress` updated → progress and gamification recomputed → teacher and guardian views read the same persisted rows. Offline quiz answers queue in IndexedDB and sync on reconnect.

**School onboarding:** institution registration creates a `PENDING_APPROVAL` school when approval is required → platform admin approves → school admin imports learners from CSV (validation, one-time credentials, guardian linking) → classes, staff, attendance, fees and timetable.

**AI simplification:** teacher uploads text or a PDF, DOCX or TXT file → backend extracts text and checks access → calls the AI service with the internal key → 4-stage pipeline → schema and safety validation → lesson, sections and key terms saved. If the AI service or provider fails, the raw text is stored and the response says `adapted: false` with a clear message.

**USSD channel:** gateway posts a cumulative input string to `/api/ussd/callback` → controller checks the channel switch and shared secret → stateless menu reads the learner by phone and returns persisted progress → `CON` or `END` plain text. No telecom gateway is contracted yet.

## 9. Deployment topology

- **Local:** backend on H2 with dev profile (port 8085), Next dev server on port 3000, optional AI service on port 8000. No credentials needed for mock mode.
- **Docker Compose:** PostgreSQL 16, Redis, backend, AI, frontend, nginx with TLS override. Config is present; the Docker runtime was not verified in this pass.
- **Render + Netlify:** `render.yaml` and `frontend/netlify.toml`. Never deployed from this tree. A keep-alive cron is required on the Render starter tier.

## 10. Architectural decisions and known debt

1. **Modular monolith** — fastest to build, test and operate for one pilot. Revisit at proven scale pressure.
2. **Soft institution reference** — deliberate; isolation is enforced and tested in services.
3. **Shared database** — deliberate for pilot; no per-tenant database.
4. **Deterministic adaptation plus AI** — the deterministic path always works; AI adds simplification and is validated on both paths.
5. **In-process rate limiting** — acceptable for one instance; not for several.
6. **Two accessibility preference stores** — instant local settings and a server profile. Deliberate; unification is future work.
7. **Legacy learner/guardian tables** — coexist with `users`-based domains; migration is future work.
8. **Observability gaps** — health endpoints exist; no Sentry or Langfuse wiring, no alerting, no central security log.
9. **PWA** — `next-pwa` 5.6 works and its production dependency findings were cleared by the 2026-12-30 lockfile update. It is still a legacy layer; a maintained service worker is the clean long-term replacement. Two high advisories remain in dev-only `parse5` via `jsdom`.
