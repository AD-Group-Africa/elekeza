# Elekeza — Engineering Reference

**Owner:** Engineering. **Reviewed for:** Harrison Muturi, Founder and CEO.
**Last verified:** 2026-12-30, branch `consolidation/2026-11-19`.
**Companion documents:** [ARCHITECTURE](../architecture/ARCHITECTURE.md), [OPERATIONS](../operations/OPERATIONS.md).

## 1. What is implemented

The backend is a Kotlin / Spring Boot modular monolith with 50 REST controllers, 23 Flyway migrations and 76 test classes. The frontend is a Next.js App Router application with 62 page routes, 101 unit tests and 9 Playwright specs. The AI service is a Python / FastAPI pipeline with 20 test modules.

| Domain | Package / folder | Implemented |
|---|---|---|
| Identity and sessions | `auth/` | Register, login, refresh rotation, logout, forgot/reset password, CSRF, BCrypt, login rate limit |
| Access control | `config/`, `security/` | Filter rules, `@PreAuthorize`, tenant checks, guardian link authority, security headers |
| Institutions | `institution/` | Registration, approval status, staff management, CSV learner import, guardian links |
| Learning | `content/`, `learner/`, `quiz/`, `exam/`, `assignments/`, `mastery/`, `personalization/` | Upload, AI simplification, lessons, quizzes, exams, submissions, progress, mastery, adaptation |
| Accessibility | `accessibility/`, frontend `features/accessibility` | Server preference profile, 40+ local settings, text-to-speech, calm and focus modes |
| Guardian | `guardian/`, `analytics/`, `privacy/` | Wards, digest, fees, progress, messaging, consent, export, erasure |
| School operations | `attendance/`, `timetable/`, `curriculum/`, `finance/`, `calendar/`, `analytics/` | Registers, timetable conflicts, curriculum tree, fees, M-Pesa payment states, reports |
| Platform administration | `platform/`, `aiusage/`, `support/`, `notification/`, `billing/`, `devices/`, `waitlist/` | Approvals, user administration, AI usage and quotas, reconciliation, deliveries, health, backups |
| Channels | `payments/`, `sms/`, `email/`, `storage/`, `ussd/` | Provider code with mock defaults; USSD internal contract (new) |
| Privacy | `privacy/` | Consent history, retention sweeps, account erasure, personal-data export (new) |
| Tutor | `tutor/`, AI service | Five tutor actions, deterministic fallback, provider attribution |

The USSD package, the personal-data export endpoint and school-scoped erasure were added on 2026-12-30. No new migration was needed for them.

## 2. API contracts

Base path `/api`. Errors are JSON with no stack traces: 400 validation, 401 `AUTH_REQUIRED`, 403 role or object denial, 404 missing, 409 conflict, 429 rate limit, 503 dependency not configured. Mutating browser calls need the `X-XSRF-TOKEN` header; the gateway callbacks are exempt and authenticate their own payloads.

### Auth — `/api/auth/*`

| Method | Path | Access | Notes |
|---|---|---|---|
| POST | `/register` | public | Creates a STUDENT; duplicate email returns 409 |
| POST | `/login` | public | 5 failures per 60 s per email and IP returns 429 |
| POST | `/refresh` | public, refresh cookie | Rotates the opaque refresh token; reuse returns 401 |
| POST | `/logout` | session + CSRF | Revokes the refresh token server-side |
| GET | `/me` | session | Identity, role, institution |
| GET | `/csrf` | public | Issues the CSRF cookie |
| POST | `/forgot-password`, `/reset-password` | public | Uniform response; hashed single-use token; real delivery needs SMTP |

### Learning and people

| Area | Endpoints (representative) | Access |
|---|---|---|
| Institution | `POST /api/institutions/register`; `GET /api/institutions/{id}/students`; `POST .../students/import`; `POST .../staff`; `POST .../staff/password-reset` | Public registration; otherwise SCHOOL_ADMIN of that school or platform ADMIN |
| Classes | `POST/GET /api/attendance/classes`; `GET/POST/DELETE /api/attendance/classes/{id}/learners` | TEACHER, SCHOOL_ADMIN; tenant-scoped |
| Content | `POST /api/content/upload/text`, `/upload/file`; `GET /api/content/lessons/{id}`; `GET /api/content/lessons/{id}/adapted?code=`; feedback and progress routes; `POST /api/content/{id}/review` (owner marks a lesson as checked; required before `content/assign`) | `ContentAccessGuard` (owner, institution, assigned learner) |
| Quiz | `GET /api/quiz/{lessonId}/start`; `POST /api/quiz/{quizId}/answer`; `POST /api/quiz/{quizId}/complete`; `GET /api/quiz/{quizId}/review` | Attempt owner; answer key never returned during the attempt |
| Learner | `GET/PUT /api/learner/preferences`; `GET /api/progress/dashboard`; `POST /api/tutor`; `GET /api/gamification/student` | Authenticated; learner-scoped |
| Teacher | `GET /api/teacher/students`; `GET /api/teacher/student/{id}` and sub-routes; `POST /api/teacher/content/assign`; `POST /api/teacher/guardian-link`; teacher analytics | Teacher and school roles, institution-scoped |
| Home child's support | `PUT /api/family/children/{id}/support-need` (the child's own guardian); `PUT /api/accessibility-profiles/{id}` accepts only `readableFont` and `textSpacing` from a guardian of a home child or staff of the learner's school |
| Guardian | `GET /api/guardian/wards`, `/wards/{id}`, `/progress`, `/learning-support`, `/reports`, `/schedule`; `GET/POST /api/guardian/messages`; `GET /api/guardian/teachers` | GUARDIAN with a currently active link; admins do not bypass |
| Notifications | `GET /api/notifications`; `POST /api/notifications/{id}/read`; `POST /api/notifications/send` | Own inbox only; messages are written to the recipient with `senderId` |
| Payments | `POST /api/payments/stkpush`; `POST /api/payments/callback`; `GET /api/payments/revenue` | SCHOOL_ADMIN; callback public and idempotent; revenue ADMIN |
| Platform admin | `/api/admin/**` for institutions, users, AI usage, quotas, reconciliation, deliveries, integration health, backup status, orphan scan | Platform ADMIN |
| Health | `GET /actuator/health` | Public, status only |

### Privacy — `/api/privacy/*` (all need a session)

| Method | Path | Access | Notes |
|---|---|---|---|
| GET | `/policy` | session | Consent wording and policy version |
| POST/GET | `/consent`, `/consent/active` | session | Grant or list consent; learner consent needs an active guardian link |
| POST | `/consent/{id}/withdraw` | owner | Keeps history, sets `withdrawn_at` |
| POST | `/erasure` | self, platform ADMIN, or SCHOOL_ADMIN for a learner, teacher or guardian in its own school | Erases identity, revokes links and sessions, keeps anonymised school records and a counts-only log |
| GET | `/erasure/history` | self | No personal data in the log |
| GET | `/export?userId=` | self, platform ADMIN, or SCHOOL_ADMIN for a managed role in its own school | **New.** JSON download; `Cache-Control: no-store`; audit event `DATA_EXPORTED` |

Export contents: account fields, learner profile, accessibility settings, consent history, guardian links, lesson progress, quiz attempts, assignment submissions, in-app notifications and erasure history. Passwords, reset tokens and refresh tokens are never included. The response states this scope in its `scope` field.

### AI service internal API (`X-Internal-Key` required; fail-closed)

`POST /ai/simplify/text`, `POST /ai/simplify/image`, `POST /ai/quiz/generate`, tutor helper routes, `POST /ai/process`, `POST /ai/ocr` (one scanned page to text), and `GET /health`. The AI service never accesses the database and never calls the backend.

### USSD gateway contract — `POST /api/ussd/callback` (new, disabled by default)

| Item | Value |
|---|---|
| Request header | `X-Ussd-Secret: <USSD_SHARED_SECRET>` |
| Request body | JSON `{ "sessionId": "...", "phoneNumber": "+2547...", "text": "", "serviceCode": "..." }` |
| `text` | The cumulative input the gateway collected for this session (`""`, then `"1"`) |
| Response | `200 text/plain`: `CON <menu>` keeps the session open; `END <message>` closes it |
| Auth failures | Missing or wrong secret returns `401` |
| Disabled or no secret | Returns `503`; no menu or learner data is exposed |
| Bad input | Blank session or phone, or text over 128 characters, returns `400` |
| Menu | `1` My progress (persisted completed lesson count and average quiz score), `2` Help, `0` Exit |
| Privacy rules | Only active STUDENT accounts; shared phone numbers are refused, not guessed; a phone number must match its last 9 digits |

A real aggregator normally sends `application/x-www-form-urlencoded` and expects form fields. The provider adapter must translate that payload into this JSON contract and add the secret header. See OPERATIONS §11 for activation steps. No live gateway is connected.

## 3. Data models

See [ARCHITECTURE §5](../architecture/ARCHITECTURE.md) for the schema map, migration history and integrity rules. Points an engineer must know before changing data:

- Add migrations as `V24__...`; never edit an applied file. Run the staging gate against a fresh database.
- Use `users.id` as the identity key for new tables. The legacy `learners` and `guardians` tables are debt.
- Enforce tenancy in the service; never trust an ID from the client.
- For erasure, anonymise the user row and keep academic rows; do not cascade-delete school history.
- `data_erasure_log` and `retention_runs` contain no personal data.
- Answer keys must not leave the server while an attempt is open.
- Store provider delivery records with masked recipients.

## 4. AI infrastructure

- **Pipeline:** stage 1 profile, stage 2 simplify, stage 3 verify (every lesson), stage 4 concepts, with retry-with-correction and schema validation.
- **Providers:** Groq (default), OpenAI, Anthropic, Google, plus a deterministic mock. `AI_CLIENT_TYPE=real` in production; the production guard rejects mock providers.
- **Auth:** backend sends `X-Internal-Key`; an empty secret on the AI side accepts nothing. Verified live on 2026-10-03: no key returns 401 on every route including `/docs`.
- **Safety:** diagnostic-phrase blacklist, key-term preservation, length floor, neutral learner context, no learner labels sent on the personalization path. Invalid output is never shown.
- **Honest failure:** when the AI service or provider fails, upload stores the raw text and returns `adapted: false` with a clear message. The tutor reports provider status and degrades; it never fakes an answer.
- **Usage and quota:** `ai_usage_records` and `ai_usage_quotas` plus platform-admin APIs; cost is null when usage or pricing is unavailable.
- **Not verified:** a positive live-provider lesson and tutor round-trip with a real key. A previous report claims a live smoke test passed, but no live evidence is in this tree and no key is present now, so this is recorded as unverified.

## 5. Frontend implementation

- Next.js App Router; route groups `(app)` and `(public)`; domain code under `src/features/<domain>/`.
- One HTTP client in `src/lib/api/`; TanStack Query for server state.
- Learner accessibility: `useAccessibilitySettings`, `AccessibilityToolbar`, calm and high-contrast themes, text scaling, read-aloud via the browser speech API, keyboard-operable `Elekeza Assist`.
- Offline: `public/sw.js`, our own service worker, registered in production builds by `providers/OfflineSupport.tsx`. It replaced `next-pwa`, which was never registered by the App Router and whose URL patterns matched nothing. `lib/deviceData.ts` empties the learner data at sign-in and sign-out. Queued quiz answers carry the user id and are sent only by that user.
- Android: `android/` is a frame around the website; `android-shell/` holds its start and error pages; `SpeechBridge.java` gives it read-aloud, which Android's in-app browser lacks.
- Mobile: responsive layouts; Capacitor 8 shell in `frontend/android/` (not built or device-tested in this pass).

## 6. Testing and verification

Commands and latest results:

| Suite | Command | Result on 2026-12-30 |
|---|---|---|
| Backend baseline (pre-change tree) | `cd backend && ./gradlew test --rerun-tasks` | **492 tests, 0 failed, 0 errors, 0 skipped** (75 suites, 10m47s) |
| Backend new and related tests | `./gradlew test --tests 'com.elekeza.backend.ussd.*' --tests 'com.elekeza.backend.privacy.*'` | **37 passed, 0 failed** across 4 classes: 14 existing privacy + 8 export/erasure + 10 USSD menu + 5 USSD controller |
| Backend full suite after changes | `./gradlew test --rerun-tasks` | **515 tests, 0 failed, 0 errors, 0 skipped** (78 suites, 6m48s) |
| Backend production JAR | `./gradlew bootJar` | **PASS** — `elekeza-backend-0.0.1-SNAPSHOT.jar`, 110,131,501 bytes |
| Frontend typecheck | `npm run type-check` | **PASS** (exit 0, after lockfile update) |
| Frontend unit | `npm test` | **101 passed, 14 files** (after lockfile update) |
| Frontend build | `npm run build` with `NEXT_PUBLIC_API_URL` | **PASS** (exit 0, 61 static pages) |
| AI offline | `python -m pytest tests -m "not live and not live_full" --ignore=tests/test_edge_cases.py` | **574 passed, 58 deselected** (exit 0) |
| Browser E2E | `npm run test:e2e` | **Not completed in this pass — host disk full (ENOSPC).** Run 1: 20 passed, 8 failed, 1 flaky, 23 did not run after the Next dev server hit ENOSPC. Runs 2 and 3: 10 and 4 tests passed, then the dev server died with the same disk error. The failures cluster in the ENOSPC period; they are not shown to be product defects and are not dismissed as unrelated. Re-run on a host with free disk. Earlier baseline (pre-change, 2026-12-30): 52 passed, 1 flaky. |
| Staging gate (prod profile, PostgreSQL 15.17) | `bash scripts/staging-gate.sh` | **PASS** 2026-12-30: 23/23 migrations, health 200, frontend `/login` 200, synthetic register/login/read, zero admin accounts |
| Production dependency audit | `npm audit --omit=dev --audit-level=high` (after `npm audit fix`) | **0 vulnerabilities** (axios 1.23.0, tar 8.2.3, es-toolkit 1.54.0). Full audit has 2 high in dev-only `parse5` via `jsdom` |
| Docker / compose / TLS | `docker compose ...` | Not run; Docker daemon is down |
| Live providers | provider credentials | Not run; no credentials |

Test rules: a page load, a button, a mock response or a bare 200 is not proof of a workflow. Browser journeys and persisted rows are the evidence.

## 7. Integration boundaries

| Integration | Code state | Verified | Missing to go live |
|---|---|---|---|
| PostgreSQL 16+ | Flyway V1–V23, validate | PostgreSQL 15.17 clean gate and restore drill (2026-12-19); PG 16+ not verified in this pass | A PG 16+ instance and one clean migration gate |
| AI provider | Client, pipeline, fail-closed auth, usage records | Offline suite and fail-closed path | Real provider key, a live lesson and tutor round-trip, written ship approval for the 2026-10-03 auth fix |
| M-Pesa / Daraja | Payment state machine, idempotent callback, reconciliation | Unit tests and mock mode | Consumer key, secret, passkey, shortcode, HTTPS callback URL, edge signature check, sandbox acceptance |
| Africa's Talking SMS | Provider, delivery ledger, DLR callback, retries | Unit tests and mock mode | API key, username, sender ID, sandbox test |
| SMTP email | JavaMail provider, delivery records | Unit tests and mock mode | Host, port, user, password, verified sender domain; one real password reset |
| Cloudflare R2 | S3 client, presigner, tenant keys | Unit tests and local disk | Account, bucket, keys, endpoint |
| USSD aggregator | Internal callback, menu, shared-secret auth, tests | Unit tests only | A contracted aggregator, its adapter, `USSD_ENABLED=true`, `USSD_SHARED_SECRET`, sandbox session tests |
| Hosting (Render / Netlify) | Blueprint and config | Config only | A host, domain, DNS, TLS, secrets, deployment approval, keep-alive cron |
| Observability | Health endpoints only | Local health checks | Sentry or equivalent, alerting, central security log |

## 8. Known engineering limitations and debt

1. **No platform-admin MFA.** Admin accounts use password plus CSRF-protected session only.
2. **No central security-event log or alerting.** Application and audit logs exist; nothing aggregates or alerts on them.
3. **Rate limits are in-process.** A second backend instance needs Redis or gateway limits. Redis is provisioned but unused.
4. **Two high npm advisories remain in dev-only `parse5` via `jsdom`** and need a jsdom major upgrade. `npm audit fix` on 2026-12-30 cleared all production dependency findings (including axios, tar, es-toolkit and minimatch).
5. **Offline changes to settings are not verified.** Offline reading, quizzes and answer sync are covered by the browser suites.
6. **Kiswahili is partial.** A dictionary toggle exists; the interface is not fully translated.
7. **Real accessibility validation is outstanding.** Automated axe checks cover tested surfaces; no keyboard-only, screen-reader or learner/specialist validation was done.
8. **USSD is an internal contract only.** No provider adapter exists; sessions are stateless by design.
9. **No physical-device test.** The Android test app is built and used on an emulator in `acceptance.yml`.
10. **A provider API key is present in older Git history.** The current tree has no secret, but the key must be rotated by its owner. History was not rewritten.
11. **Analytics screens** use persisted rows, but a full check that every chart excludes demo data was not done in this pass.
12. **Data export scope** covers the listed entities only; uploaded files, AI adaptation cache rows and audit rows are not in the export.
