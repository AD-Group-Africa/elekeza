# Elekeza — DATA & API

> **Authoritative data-model and API reference.** Maintained set: see the root [`README.md`](../README.md).

## 1. Core entities and relationships

| Area | Entities | Key relations / notes |
|---|---|---|
| Identity | `User`, `RefreshToken` (SHA-256 hashed, rotated) | `users.institution_id` = deliberate soft reference (no FK) — isolation enforced in services, tested |
| Institution | `Institution` | FK root for tenancy; plan fields exist (no billing engine) |
| People | `GuardianLink` (guardianId ↔ learnerId, `relationship` ∈ PARENT / CAREGIVER / OLDER_SIBLING / LEGAL_GUARDIAN / OTHER); `LearnerProfile.gradeLevel` (`grade_level`, nullable) | one learner → many guardians, one guardian → many learners; grade is persisted by CSV import (V22) |
| Content | `Content` (+ raw text), `LessonSection`, `KeyTerm` | teacher-owned; `ContentAccessGuard` = institution/ownership/assigned-progress rule |
| Quiz | `Quiz`, `QuizQuestion`, `QuizAttempt`, `QuizAnswer` | answer key never returned while answering; attempts unique per user+quiz (409 on duplicate); server-side scoring only |
| Progress | `LessonProgress` (unique user+content) | updated in the same transaction as quiz completion; FKs CASCADE |
| Personalization | `LearnerProfile.preferences` JSONB (source-labelled entries), `ContentAdaptation` (unique learner+content+code + source hash), `AdaptationEvent` | learner-scoped cache; events append-only |
| Accessibility | `AccessibilityProfile` (ttsEnabled etc.) | server mirror of learner prefs |
| Notifications | `Notification` (userId, senderId, type, title, body, read, link) | this table is also the messages store; messages are saved against the **recipient** with `senderId` recorded (EL-NEW-02 fixed in V17) |
| Payments / finance | `MpesaTransaction` (merchantRequestId+checkoutRequestId, state machine), finance `Payment` / `Charge` | callback idempotent, amount-bound, terminal states final |
| Support | `SupportFlag`, `Intervention`, `Deadline` | learner_id FK → users CASCADE |
| AI usage | `AiUsageRecord`, `AiUsageQuota` | per-request usage/cost records and per-school/global quotas (V23) |
| Delivery / ops | `SmsDelivery`, `EmailDelivery`, `PaymentReconciliationEvent` | retry/DLR state, delivery visibility, unmatched payment events (V23) |
| Platform admin | `Institution.approvalStatus`, suspend/reactivate fields | approval workflow; PENDING until platform admin approves (V23) |
| Audit | `audit_log` (via `AuditLogService`) | admin-readable |

**Known integrity notes:** `users.institution_id` soft reference (deliberate); legacy dual learner
identity (documented debt); per-learner deletion workflow **not implemented** (must-have before scale).

## 2. Database schema and migration history

- **Flyway owns the schema** — `V1__baseline_schema.sql` … `V23__sms_storage_ai_usage_platform_admin.sql`;
  append-only; **never edit an applied migration** (ship `V24+` forward-only). Precedent: V14 was aligned
  in place before any durable DB applied it.
- `V2__seed_demo.sql` is **gated by `DEMO_SEED_ENABLED`** — prod boots with `users = 0` (verified).
- Migration list: V1 baseline · V2 seed_demo · V3 quiz_answers · V4 support/interventions/deadlines ·
  V5 content_raw_text · V6 notification_links · V7 personalization · V8 exams · V9 exam_marking · V10
  attendance · V11 school_fees · V12 assignments · V13 pilot_completion · V14 curriculum_hierarchy ·
  V15 devices_regions_billing · V16 fix_demo_admin_institution · V17 messaging_sender · V18
  payment_integrity · V19 feature_flag_overrides · V20 deadline_county_scope · V21
  privacy_consent_erasure_retention · V22 learner_grade_level · V23 sms_deliveries, email_deliveries,
  ai_usage_records, ai_usage_quotas, platform admin fields (institution approval status, payment
  reconciliation events, storage maintenance).

## 3. API endpoint groups

Base path `/api`. Error convention: JSON, no stack traces; 401 `AUTH_REQUIRED`, 403 role/object
denials, 429 rate limit, 409 conflicts, 400 validation.

### Auth — `POST|GET /api/auth/*`

| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | `/auth/register` | public | creates STUDENT only; 409 duplicate |
| POST | `/auth/login` | public | 429 after 5 fails / 60 s per email+IP |
| POST | `/auth/refresh` | public (cookie) | rotates hashed refresh token; reuse → 401 |
| POST | `/auth/logout` | auth | revokes refresh server-side |
| GET | `/auth/me` | auth | identity + role + institutionId |
| GET | `/auth/csrf` | public | mints CSRF cookie token (GET, not POST) |
| POST | `/auth/forgot-password` , `/auth/reset-password` | public | single-use hashed token; never reveals account existence |

### Institution & people

| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | `/institutions/register` | public | 201 → institution + SCHOOL_ADMIN |
| GET | `/institutions/{id}/students` | SCHOOL_ADMIN (own) / ADMIN | 403 cross-tenant |
| POST | `/institutions/{id}/students/import` | SCHOOL_ADMIN (own) / ADMIN | CSV template with up to 8 columns (header must be a leading, in-order subset); 2 MB and 1000-row caps; whole-row validation before any write; returns ImportResult with per-row `errors` |
| POST | `/institutions/{id}/staff` | SCHOOL_ADMIN (own) / ADMIN | `{email,name,role}` → one-time `tempPassword` in response only |
| POST | `/institutions/{id}/staff/password-reset` | SCHOOL_ADMIN | standard single-use token email flow |
| Classes | `POST /attendance/classes`, `GET /attendance/classes`; `GET/POST /attendance/classes/{id}/learners`, `DELETE . . /{learnerId}` | TEACHER / SCHOOL_ADMIN | class creation and enrolment implemented (EL-F-007 resolved); tenant-scoped, duplicate name 409 |

### Content & lessons

| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | `/content/upload/text` | TEACHER+ | `{title,text,subject}` → `{lessonId,adapted,message}`; AI failure → honest fallback to raw text |
| POST | `/content/upload/file` | TEACHER+ | PDF/DOCX/TXT; 10 MB cap; allow-list; flattened storage names |
| GET | `/content/lessons/{id}` | access-guarded | institution / ownership / assigned rule |
| GET | `/content/lessons/{id}/adapted?code=` | access-guarded | `original\|clearer\|step_by_step\|spaced\|detailed`; learner-scoped cache |
| POST | `/content/lessons/{id}/feedback` | access-guarded | `{helpful, code}` |
| PATCH | `/content/lessons/{id}/sections/{sectionId}/progress` | auth | time spent |
| POST | `/content/lessons/{id}/term-tap` | auth | key-term interaction event |

### Quiz

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET | `/quiz/{lessonId}/start` | access-guarded | never returns answer key |
| POST | `/quiz/{quizId}/answer` | attempt owner | JSON-number `questionId` + `selectedOptionId` letter |
| POST | `/quiz/{quizId}/complete` | attempt owner | body `List<AnswerSubmission>{questionId,selectedOption}`; 409 on duplicate attempt; score server-computed |
| GET | `/quiz/{quizId}/review` | attempt owner | own completed attempt only |

### Learner experience

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET / PUT | `/learner/preferences` | STUDENT (self) | effective map / `{key,value}` |
| GET | `/progress/dashboard` | auth | completedLessons, quizzesTaken, recentLessons, upcomingQuizzes |
| POST | `/tutor` | STUDENT | `{action, lessonId}`; AI-degradation journey covers outage |
| GET | `/gamification/student` , `/analytics/student` | STUDENT | computed from persisted completions |

### Teacher

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET | `/teacher/students` | TEACHER | institution-scoped |
| GET | `/teacher/student/{id}` (+`/progress`, `/learning-support`) | TEACHER / SCHOOL_ADMIN / ADMIN | 403 other institution |
| POST | `/teacher/content/assign` | TEACHER | bulk assign → LessonProgress + notification |
| POST | `/teacher/student/{id}/learning-preferences` | TEACHER+ | guidance; **409 if learner chose that key** |
| POST | `/teacher/guardian-link` | TEACHER / ADMIN | link guardian ↔ learner |
| GET | `/analytics/teacher/quiz-results` | TEACHER | per-question analytics, completed attempts only |
| Attendance | class-session endpoints | TEACHER | register save idempotent per day; 403 foreign class |

### Guardian

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET | `/guardian/wards` | GUARDIAN | linked wards only |
| GET | `/guardian/wards/{id}` (+`/progress`) | GUARDIAN (linked) | 403 cross-family |
| GET | `/guardian/wards/{id}/learning-support` | GUARDIAN (linked) | plain-language summary, no labels |
| GET | `/guardian/reports` , `/guardian/schedule` | GUARDIAN | per-ward reports / pending assignments |
| Messages | `POST/GET /guardian/messages`, `GET /guardian/teachers`, `POST /notifications/send`, `GET /teacher/messages` | GUARDIAN / TEACHER | recipient-addressed with sender recorded (EL-NEW-02 fixed); **in-app only** — SMS/email/push are mocked |

### Notifications / payments / ops

| Method | Path | Auth / Notes | Notes |
|---|---|---|---|
| GET | `/notifications` | auth | own only |
| POST | `/notifications/{id}/read` | owner | |
| POST | `/payments/stkpush` | SCHOOL_ADMIN / ADMIN | 503 when Daraja unconfigured (honest) |
| POST | `/payments/callback` | public, CSRF-exempt | state machine + amount binding + idempotency; forged → `ResultCode: 1`, replay → no-op |
| GET | `/payments/revenue` | ADMIN | aggregates COMPLETED |
| GET | `/actuator/health` | only exposed actuator endpoint; `show-details: never` | |
| GET | `/health` (ai-elewa :8000) | public | `{"status":"ok"}`; provider fail-fast at boot on non-real provider |

### Platform administration (`ADMIN` only)

| Area | Endpoints | Notes |
|---|---|---|
| Institutions | approve / suspend / reactivate | approval workflow; school admin login blocked until APPROVED |
| Users | search, activate/deactivate, revoke sessions | session revocation enforced server-side |
| AI usage | `/api/admin/ai-usage`, `/api/admin/ai-usage/quotas`, PUT quotas | KPIs, filters, quota configuration |
| Payments | reconciliation queue | unmatched/mismatch events, status updates |
| Delivery & health | SMS/email delivery visibility, integration health, backup status, orphan scan | recipients masked; no secret values returned |

### AI service internal interfaces (`X-Internal-Key`)

| Method | Path | Purpose |
|---|---|---|
| POST | `/ai/simplify/text` , `/ai/simplify/image` | 4-stage lesson pipeline |
| POST | `/ai/quiz/generate` | quiz generation |
| POST | `/ai/quiz/adaptive-response` , `/ai/quiz/wrong-answer-flow` | tutor feedback flows |
| POST | `/ai/process` | content processing orchestration |
| GET | `/health` | liveness |

## 4. Internal service interfaces

```text
Frontend → Backend AiClient (Spring, ai.client.type = mock | real)
        → ai-elewa FastAPI (X-Internal-Key)
        → LLM provider (Groq default; openai / anthropic / google supported)
```

- Service-to-service auth: shared secret in the `X-Internal-Key` header (`AI_INTERNAL_SECRET` ↔
  `INTERNAL_SECRET`). AI service never touches the database and never calls back into Spring — it receives
  context and returns structured JSON.
- `ai.client.type=mock` (dev default) returns deterministic lessons from the learner's SNE profile — the
  whole product is testable with zero credentials. `real` requires a provider key.
- Graceful degradation verified live: when ai-elewa is unreachable or rejects the key, upload still stores
  the document and returns `adapted: false` with an honest error message.
- No tool-calling exists; the AI layer receives server-side context only, so it cannot cross tenant
  boundaries (the backend authorizes every request before constructing AI context).

## 5. Data lifecycle and retention

- **Auth:** refresh tokens rotated + revoked server-side; password reset tokens hashed, single-use,
  expiring; consuming a reset revokes sessions.
- **Learner data:** consent (privacy module, V21), erasure (withdrawal → retention windows), retention
  schedules (withdrawn consent rows retained 730 days as proof, then no longer needed).
- **Content:** uploads stored with flattened UUID names (path-traversal-safe), 10 MB cap, extension
  allow-list; raw extracted text retained alongside content.
- **Engagement:** append-only events, no PII.
- **Backups:** `scripts/db-backup.sh` (pg_dump -Fc, `pg_restore --list` verification, retention) and
  `scripts/db-restore-drill.sh`; drill **PASSED** (2026-10).
- **Deletion:** institution cascade exists; per-learner deletion workflow not implemented (documented
  must-have before scale beyond one pilot cohort).

## 6. Data validation and integrity constraints

- Server-side validation everywhere; malformed JSON → 4xx generic body; no stack traces.
- SQL injection: JPA parameterized only; no raw SQL.
- XSS: React escaping; no `dangerouslySetInnerHTML` in learner flows.
- SSRF: fixed provider endpoints only; no user-supplied URLs.
- File uploads: 10 MB cap, extension allow-list, MIME declared-type check, path-traversal fix verified
  (flattened names).
- Key integrity: quiz answer key never returned while answering; attempts unique per user+quiz (409);
  score server-computed only.

## 7. Security requirements for endpoints (summary)

- Public: auth, waitlist, health, read-only billing/country catalogs.
- Auth-required: everything else.
- CSRF-exempt (deliberate): login, register, refresh, csrf, forgot/reset, `/api/payments/callback`.
- Mutating endpoints require CSRF double-submit except the exempt list.
- Tenant-scoped endpoints re-derive tenancy server-side; cross-tenant access → 403 (never 404 for
  learners per current implementation; guardian cross-family → 403).
