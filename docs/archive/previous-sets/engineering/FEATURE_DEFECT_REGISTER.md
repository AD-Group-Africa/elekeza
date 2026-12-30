# FEATURE DEFECT REGISTER

**Date:** 2026-12-13 · **Branch:** `consolidation/2026-11-19` · **HEAD:** `6247791`

Status key: **OK** = code present, no defect found in this pass · **PARTIAL** = code present but a
required part is missing · **BROKEN** = code present and known not to work · **BLOCKED** = needs an
external credential or decision · **NV** = not verified by execution in this pass.

This register is code-and-evidence based. A screen existing is **not** evidence that its backend
works. Executed evidence exists only where the Evidence column says so. Backend suite: 433 passing.

> **Update, 2026-12-13 validation sprint:** the rows marked **NV** now have some execution behind
them. 52 browser tests pass (`JOURNEY_ACCEPTANCE_MATRIX.md`), and PostgreSQL 16.9 ran all 21
> migrations plus 11 HTTP checks. What is still unproven per row: assignments, CSV import, timetable,
> payments, analytics reconciliation, subscription state.

## 1. Functionality matrix

| Feature | Existing implementation | Defect | Required correction | Test evidence |
|---|---|---|---|---|
| Authentication | `AuthController`, cookie session, refresh tokens, CSRF | None found | — | 433 backend tests green; live HTTP 2026-12-04 |
| Registration | `POST /api/auth/register` | Role/institution selection policy not verified | Document allowed self-registration roles | NV (unit only) |
| Password recovery | `POST /api/auth/forgot-password`, reset token table | **P1: token is created but no email leaves without SMTP** | Configure SMTP; prove reset end-to-end | NV — no SMTP |
| Role-based permissions | `SecurityConfig` route rules, `@PreAuthorize` | None found | — | Unit + prior live 403 checks |
| School registration | `POST /api/institutions`, onboarding page | Public onboarding path not executed | Verify end-to-end with a fresh school | NV |
| Institution configuration | `InstitutionController`, `/api/institutions` | None found | — | NV |
| Learner enrolment | CSV import (`school/import`) + `POST /attendance/classes/{id}/learners` | Import not executed | Run a real 8-column import | NV |
| Staff management | `StaffManagementController`, temp passwords | None found | — | NV |
| Class creation | `POST /api/attendance/classes` (school admin), `ClassesScreen` with "New class" | **Fixed; docs still say seed-only** | Correct roadmap/matrix text | Code verified; no E2E |
| Attendance | `AttendanceController` roster + sessions | None found | — | NV |
| Timetables | `TimetableController` with conflict detection | None found | — | NV |
| Curriculum | `CurriculumController`, V14 hierarchy | None found | — | NV |
| Learning content | `ContentController`, lesson pages | PDF/DOCX extraction not exercised | Test uploads | NV |
| Lesson simplification | AI `/ai/simplify/*`, 4-stage pipeline | **BLOCKED: no real provider key**; positive path never demonstrated | Supply `AI_API_KEY`, run live tests | AI unit only |
| Quizzes | `QuizController`, server-side scoring | None found | — | Unit green |
| Examinations | `ExamController`, `/exam`, `/student-exams` | Attempt limits and autosave not executed | Browser test | NV |
| Assignments | Two controllers (`assignments/`, `teacher/`) | Route duplication needs review | Map routes; merge if duplicate | NV |
| Guardian accounts | `GuardianController` | Guardian self-registration absent **by design** | Confirm admin-mediated flow is the policy | NV |
| Ward linking | Link lifecycle + revocation | None found | — | 13/13 revocation tests (prior run) |
| Messaging | `MessageController` recipient-addressed, `V17`, both inboxes | **Fixed; docs still say sender-only**. Delivery is in-app only (no push/SMS) | Correct docs; define notification expectation | Unit green; no E2E |
| Reports | `GuardianReportsController`, `/api/analytics` | Analytics data source (real vs demo) not confirmed | Verify against a seeded school | NV |
| School finance | `FinanceController`, charges, receipts | None found | — | NV |
| Fees | `/api/finance`, guardian fees screens | Balances not reconciled in this pass | Reconcile with a test school | NV |
| Payments | `MpesaController`, `MpesaService` STK push | **BLOCKED: no Daraja credentials**; live callback unsigned at edge | Supply credentials; verify callback allowlist | Mock only |
| Accessibility | Profiles API, 40+ toggles, TTS, reduced motion | **No automated axe CI gate** despite CI comment | Add axe job or correct the claim | Manual only |
| AI functionality | Tutor + simplify + quiz generation | **BLOCKED: no provider key**; fail-closed verified | Supply key; run live suite | Unit + fail-closed probe |
| Notifications | `NotificationController`, `NotificationService` | Email/SMS providers default to mock | Supply SMTP + Africa's Talking | Mock only |
| Privacy and consent | `PrivacyController`, V21, erasure service | Erasure anonymises; **no per-learner record deletion** | Add learner-record erasure path + retention | Unit green |
| Audit logs | `AuditLogController`, `AuditLogService` | None found | — | NV |
| Subscription management | `BillingController`: plans, entitlements, subscriptions, invoices | State machine only; **no payment processor** | Integrate M-Pesa or a processor | NV |
| Platform administration | `/api/admin/flags`, `/api/admin/retention`, `super-admin` page | None found | — | NV |

## 2. Defects found in this pass

### D-2027-01 — P1 — Password reset sends no email
- **Where:** `AuthController` reset flow, `JavaMailEmailProvider`, `application-prod.yaml` SMTP block.
- **Effect:** a real user who forgets a password cannot recover the account. A teacher cannot be
  onboarded by email.
- **Why it matters commercially:** it is the first support ticket of every pilot school.
- **Fix:** set `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`; prove one reset end-to-end.
- **Verification:** request reset → receive mail → set new password → log in.

### D-2027-02 — P1 — Documentation says two delivered features are open
- **Where:** `docs/ROADMAP-AND-RELEASE.md` §5; `docs/audit/2026-12/02_FEATURE_COMPLETION_MATRIX.md`.
- **Effect:** EL-NEW-02 (sender-only messaging) and EL-F-007 (no class creation) are listed as open.
  Both are implemented in the working tree. The team under-credits its own work and a buyer reading
  the docs sees a weaker product.
- **Fix:** one-line change per document. No code change.
- **Verification:** no "Open" marker for either ID.

### D-2027-03 — P1 — No per-learner erasure
- **Where:** `privacy/AccountErasureService.kt`.
- **Effect:** erasure is account-level and anonymises the user row. It keeps academic records
  (deliberate). There is no path to delete one learner's records on a guardian request while the
  school keeps its registers.
- **Fix:** define the retention policy, then a learner-record erasure endpoint with an audit row.
- **Verification:** guardian request → records removed or anonymised per policy → audit row present.

### D-2027-04 — P2 — CI/CD is split across two systems
- **Where:** `.github/workflows/ci.yml`, `.gitlab-ci.yml`.
- **Effect:** the GitLab file targets a remote that does not exist. Coverage is unclear.
- **Fix:** keep GitHub CI; archive or delete GitLab CI after job-by-job comparison.

### D-2027-05 — P2 — Redis is deployed but unused
- **Where:** `docker-compose.yml`, `render.yaml`; 0 references in backend source.
- **Effect:** an operational dependency with no purpose; rate limits are per instance.
- **Fix:** remove, or implement shared rate limiting and cache.

### D-2027-06 — P2 — `PORT` is ignored
- **Where:** no `server.port` property; `render.yaml` pins `PORT: 8080`.
- **Effect:** any change to `PORT` silently breaks routing.
- **Fix:** `server.port: ${PORT:8080}`; boot check.

### D-2027-07 — P2 — Analytics controller duplication
- **Where:** `AnalyticsController`, `EngagementController`.
- **Effect:** two sources of engagement numbers. Divergence is likely.
- **Fix:** map both route sets; merge or document the split.

### D-2027-08 — P2 — Unmarked live-server AI tests (measured: 31 tests)
- **Where:** `ai-elewa/tests/test_edge_cases.py`.
- **Effect:** a bare `pytest` fails against a healthy codebase; developers lose trust in red builds.
  Measured 2026-12-13: 572 pass, **31 fail** without uvicorn on :8000; all 31 pass with it.
- **Fix:** convert to `TestClient` or add the `live` marker. `test_error_handling.py` is not affected.

### D-2027-09 — P2 — No third-party licence inventory, no repository licence
- **Where:** repository root.
- **Effect:** cannot sign a school contract that warrants the right to use the software.
- **Fix:** add `LICENSE`, `THIRD_PARTY_LICENCES.md`.

### D-2027-10 — P3 — Accessibility gate claim is unbacked
- **Where:** `.github/workflows/ci.yml` comment vs `docs/ROADMAP-AND-RELEASE.md` §5.
- **Effect:** accessibility status is unknown. Do not claim WCAG conformance.
- **Fix:** add a real axe job or remove the claim.

### D-2027-11 — P3 — Debug residue in the AI service
- **Where:** `ai-elewa/*.log`, `repomix-ai.xml`, `config.py.before-qwen.ps1`.
- **Effect:** noise; possible leakage of local paths or prompt text in logs.
- **Fix:** delete; add `*.log` to `.gitignore`.

## 3. Features that are blocked, not broken

| Feature | Blocker | Owner |
|---|---|---|
| Live AI output | `AI_API_KEY` | operator |
| Live M-Pesa | Daraja credentials + Safaricom approval | operator + Safaricom |
| SMS | Africa's Talking key + sender ID | operator |
| Email | SMTP credentials | operator |
| File storage | Cloudflare R2 credentials (falls back to local disk) | operator |
| Deployments | Host, DNS, TLS, deploy authorisation | founder |

## 4. What would raise confidence fastest

1. One browser journey per role against a seeded local stack (Playwright, ~1 day).
2. SMTP configured and one password reset proven (~2 hours).
3. A real 8-column learner CSV import proven (~2 hours).
4. PostgreSQL 16 migration gate (~1 hour).
