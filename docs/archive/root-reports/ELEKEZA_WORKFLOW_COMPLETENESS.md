# ELEKEZA — WORKFLOW COMPLETENESS

**Date:** 14 December 2026
**Scope:** school registration through reporting, traced against a live dev boot
**Method:** read the controllers and screens, then call the real endpoints with the demo accounts.
**Classification vocabulary:** VERIFIED WORKING · VERIFIED INCOMPLETE · VERIFIED BROKEN ·
NOT IMPLEMENTED · NOT TESTED · BLOCKED BY EXTERNAL DEPENDENCY

---

## 1. Evidence base

Two scripts were added and run against the dev profile (`bootRun --args=...dev`, H2 in-memory,
port 8085):

- `scripts/audit-2026-12-smoke.sh` — **19 pass, 1 fail** (the README's superadmin account).
- `scripts/audit-2026-12-journeys.sh` — **25 pass, 0 fail**.

Together they exercise 45 checks across all five roles, including 10 synthetic CSV learners and one
new school registration. The single failure is a documentation mismatch, not a workflow break.

---

## 2. Journey-by-journey result

### 2.1 School registration — VERIFIED WORKING

| Check | Evidence |
|---|---|
| Public registration endpoint | `POST /api/institutions/register` |
| Live result | **201**; institution created and a `SCHOOL_ADMIN` created |
| New administrator can sign in | **200** live |
| Duplicate admin email | Clean 409, covered by `DuplicateAdminRegistrationTest` |
| Frontend screen | `/school/onboarding` |
| Gap | No verification email, no institution-approval step, no terms capture on this path |

### 2.2 Teacher registration and management — VERIFIED WORKING

| Check | Evidence |
|---|---|
| Create teacher | `POST /api/institutions/{id}/staff` → **201** live |
| One-time temporary password | Returned once in the create response (observed) |
| List staff | **200** live |
| Deactivate / reactivate | `PATCH .../{userId}/active`, tested |
| Seat limit | Enforced against `institution.maxTeachers`, tested |
| No platform ADMIN creation | Role restricted to TEACHER / SCHOOL_ADMIN, tested |
| Gap | The temporary password is also emailed through the mock provider, so the response is the only real channel. Password reset needs SMTP (see §3.8). |

### 2.3 Learner registration — VERIFIED WORKING

| Path | Evidence |
|---|---|
| Self-registration | `POST /api/auth/register`, role forced to STUDENT, 201 in backend tests |
| School CSV import | **10 rows, 10 created, 0 failed** live |
| Credentials handover | Learner and guardian temporary passwords returned once |
| Gap | `grade` and `guardianPhone` are dropped (see data audit DI-04 / DI-05) |

### 2.4 Learner profiles — VERIFIED INCOMPLETE

| Check | Evidence |
|---|---|
| Roster with SNE type and progress | `GET /api/institutions/{id}/students` → 200 live |
| Profile detail screen | `LearnersScreen`, `LearnerRecord` |
| Learner preferences ("How I Learn") | `GET /api/learner/preferences` → 200 live |
| Gap | Grade is always `null` in the roster because import discards it |
| Gap | No screen for editing a learner's core record (name, grade, class) — admin can only link guardians, deactivate, and re-import |

### 2.5 Educational assessments — VERIFIED INCOMPLETE

| Check | Evidence |
|---|---|
| Quiz start | `GET /api/quiz/1/start` → **200** live; answer key not returned |
| Quiz completion and scoring | Server-scored; covered by `QuizReviewTest`, `QuizStartConcurrencyTest` |
| Exams available to learner | `GET /api/exams/available` → **200** live |
| Exam creation / publish / results | Controller exists; `ExamApiTest` passes |
| Gap | A quiz attempt was not submitted live in this audit; scoring is test-verified only |
| Gap | No parent-visible assessment report beyond guardian reports (screen-only) |

### 2.6 Individualised learning plans — NOT IMPLEMENTED

`/teacher/plans` is a `ComingSoon` placeholder: "Group lessons into saved, shareable lesson plans
for each subject and term." There is no plan entity, API or database table. "How I Learn"
preferences, teacher guidance and support signals are adjacent capabilities, but they are **not**
an individualised education plan.

**This is the largest product gap against the brief.** Do not describe Elekeza as delivering
individualised learning plans.

### 2.7 Learning content delivery — VERIFIED INCOMPLETE

| Check | Evidence |
|---|---|
| Open a lesson | `GET /api/content/lessons/1` → **200** live |
| Sections, key terms, adapted variants | `LessonView`, `AdaptedLessonView`; tests pass |
| Content upload (text / PDF / DOCX) | Endpoints exist; `ContentProcessingFlowTest` passes |
| Gap | A live upload was not performed in this audit |
| Gap | File upload ignores an SNE type (passes `null`), while text upload accepts one |
| Gap | `/api/content/list` returns only the caller's own content to teachers; colleagues' shared content is not listed there |

### 2.8 Parent / guardian engagement — VERIFIED WORKING

| Check | Evidence |
|---|---|
| Ward list | `GET /api/guardian/wards` → 200 live, correct child only |
| Ward detail | `GET /api/guardian/wards/3` → 200 live |
| Daily digest | `GET /api/guardian/wards/3/digest` → 200 live |
| Reports | `GET /api/guardian/reports` → 200 live |
| Schedule | `GET /api/guardian/schedule` → 200 live |
| Analytics | `GET /api/analytics/guardian` → 200 live |
| Messaging | Recipient-addressed with `sender_id`; tenancy checked; tests pass |
| Revocation takes effect immediately | 13/13 `GuardianRevocationAuthorizationTest` |
| Gap | SMS and email are mock providers (`BLOCKED BY EXTERNAL DEPENDENCY`) |
| Gap | Guardian self-registration is intentionally absent; a school must link the guardian |

### 2.9 Progress tracking — VERIFIED WORKING

`GET /api/progress/dashboard` → 200 live for the learner; guardian analytics and teacher progress
endpoints → 200. Progress is transactionally tied to quiz completion and recomputed from persisted
rows. Gamification and mastery are covered by their tests.

### 2.10 School reporting — VERIFIED INCOMPLETE

| Check | Evidence |
|---|---|
| School admin analytics | `GET /api/analytics/admin` → 200 live |
| Platform overview | `GET /api/analytics/admin/overview` → 403 for a school admin, 200 design for platform ADMIN |
| Attendance summary | `GET /api/attendance/summary` → 200 live |
| Gap | No report export (PDF/CSV). Reporting is screen-only. |
| Gap | The security filter permits SCHOOL_ADMIN on `/analytics/admin/overview` while the method requires ADMIN. The effective answer is 403; the configuration is inconsistent, not unsafe. |

### 2.11 Administrative management — VERIFIED WORKING

| Check | Evidence |
|---|---|
| Roster | 200 live |
| Staff management | 201 / list 200 live |
| Classes | `POST /api/attendance/classes` exists, is wired to `ClassesScreen`, and `ClassManagementApiTest` passes. **The docs' EL-F-007 ("no class-creation API") is stale.** |
| Attendance | Classes and summary 200 live |
| Finance | `FinanceApiTest` passes; live finance not exercised |
| Audit log | `GET /api/admin/audit` → 200 live as platform ADMIN |
| Devices, billing, curriculum | Controllers and tests exist; not exercised live |

---

## 3. Navigation and screens

| Check | Result |
|---|---|
| Route access map covers every signed-in page | `routes.test.ts` passes |
| Role menus | `src/config/navigation.ts`; teacher (16 items), learner (10), guardian (6), school admin (11), platform admin (12) |
| Mobile bottom navigation | Learner and guardian only, by design |
| Placeholder screens | 4: `/marketplace`, `/government`, `/therapist`, `/teacher/plans` |
| Broken links found | None in the route map or live probes |
| Duplicate learner surfaces | `/student-home` and `/learner/*` both exist; the app pod uses both, which is confusing but not broken |

The four placeholders are labelled "Coming Soon" and make no false claims. They should not appear
in an institutional demonstration as if they were delivered.

---

## 4. Gaps summary for institutional conversations

**Delivered and shown live:** school onboarding, staff accounts, learner import, learner and
teacher authentication, lessons, quiz start, exam list, progress, guardian wards/digest/reports,
attendance, analytics, audit log.

**Delivered but not demonstrated live:** quiz completion and scoring, exam attempts and marking,
content upload, finance and M-Pesa mock chain, assignments submission and grading, timetable,
curriculum, privacy erasure.

**Not delivered:** individualised learning plans, report export, USSD, native mobile app,
guardian self-registration, real SMS/email/payments.

---

## 5. Findings register

| ID | Finding | Classification |
|---|---|---|
| WF-01 | School registration and first admin login | VERIFIED WORKING |
| WF-02 | Teacher creation with one-time password and seat limit | VERIFIED WORKING |
| WF-03 | Learner CSV import with credential handover | VERIFIED WORKING |
| WF-04 | Learner roster and preferences | VERIFIED INCOMPLETE (grade dropped, no profile edit) |
| WF-05 | Quiz start and exam availability | VERIFIED INCOMPLETE (attempt not submitted live) |
| WF-06 | Individualised learning plans | NOT IMPLEMENTED |
| WF-07 | Lesson delivery read path | VERIFIED WORKING |
| WF-08 | Content upload live path | NOT TESTED |
| WF-09 | Guardian wards, digest, reports, schedule, analytics | VERIFIED WORKING |
| WF-10 | Guardian↔school messaging | VERIFIED WORKING (tests); delivery channels blocked |
| WF-11 | Progress tracking | VERIFIED WORKING |
| WF-12 | School reporting is screen-only, no export | VERIFIED INCOMPLETE / NOT IMPLEMENTED |
| WF-13 | Class creation exists and works; docs say it does not | VERIFIED WORKING (documentation stale) |
| WF-14 | Admin management, attendance, audit log | VERIFIED WORKING |
| WF-15 | Four placeholder screens | NOT IMPLEMENTED (honestly labelled) |

---

## 6. Low-risk defect fixes

No product code was changed. The clearly scoped defects found here (dropped `grade` and
`guardianPhone`, unenforced 2 MB limit, stale docs) need an owner decision or a schema change and a
re-test, so they are recorded rather than patched silently. The two new audit scripts are additive
and were run successfully.
