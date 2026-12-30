# USER JOURNEY ACCEPTANCE MATRIX

**Updated:** 2026-12-13, second pass (browser runs executed)
**Rule:** a journey is **PASS** only with executed evidence. **PARTIAL** means the main path ran but
one or more listed scenarios did not. **NOT RUN** means no test touched it.

## 1. Status after the browser runs

| Persona | Defined | PASS | PARTIAL | NOT RUN |
|---|---|---|---|---|
| Learner | 8 | 5 | 2 | 1 |
| Guardian | 8 | 2 | 3 | 3 |
| Teacher | 9 | 5 | 1 | 3 |
| School administrator | 10 | 1 | 4 | 5 |
| Platform administrator | 7 | 0 | 2 | 5 |
| **Total** | **42** | **13** | **12** | **17** |

Evidence: 52 automated browser tests in `frontend/e2e/` (9 spec files, Chromium), all passed.
Backend for the browser runs: dev profile on H2. Database runs: PostgreSQL 16.9 (see
`TEST_EVIDENCE.md`). No acceptance claim rests on code reading alone.

## 2. Which test covers which journey

| Journey | Executed test | Result |
|---|---|---|
| L1 Log in | `journey.spec.ts` login, wrong password, logout; `theme-and-access` role guard | PASS |
| L2 Recover account | `journey.spec.ts` forgot-password: neutral message only | PARTIAL — no mail is sent without SMTP |
| L3 Dashboard | `journey.spec.ts` learner home; `a11y` learner home scan | PASS |
| L4 Read a lesson | `journey.spec.ts` home → lesson → sections; `exhibition` assistive learning | PASS |
| L5 Progress through a lesson | `offline.spec.ts` queue and sync; lesson progress in journey | PARTIAL — no refresh-mid-lesson test |
| L6 Take a quiz / exam | `journey.spec.ts` quiz + score; `exam.spec.ts` start, autosave, submit, replay 409 | PASS |
| L7 Submit an assignment | none | NOT RUN |
| L8 Accessibility settings | `journey.spec.ts` preferences; `theme-and-access` persistence; `a11y` | PASS |
| G1 Onboard a guardian | `exhibition` guardian journey on a seeded account | PARTIAL — no admin-mediated creation test |
| G2 Verify identity | none | NOT RUN |
| G3 Link a ward | `journey.spec.ts` foreign ward denied | PARTIAL — no link/revoke test |
| G4 Manage consent | none | NOT RUN |
| G5 View ward progress | `journey.spec.ts` ward card → detail | PASS |
| G6 Read reports | `attendance-finance` guardian fees and balances | PARTIAL — reports page not tested |
| G7 Message a teacher | `exhibition` messaging round-trip | PASS |
| G8 Exercise data rights | none | NOT RUN |
| T1 Log in | `journey.spec.ts`; role guard tests | PASS |
| T2 School context | `journey.spec.ts` teacher students page | PASS |
| T3 Create a class | Class creation proven on PG16 by HTTP (201, 409, 404); no UI test | PARTIAL |
| T4 Enrol learners | API proven on PG16; no UI test | NOT RUN in browser |
| T5 Take attendance | `attendance-finance` mark and save register | PASS |
| T6 Create a learning activity | none | NOT RUN |
| T7 Mark an assignment | none | NOT RUN |
| T8 Review progress | `journey.spec.ts` progress tracking | PASS |
| T9 Message a guardian | `exhibition` messaging round-trip | PASS |
| A1 Register the school | `attendance-finance` onboarding creates SCHOOL_ADMIN | PASS |
| A2 Verify the institution | none | NOT RUN |
| A3 Add staff | `school-admin-modules` staff list shows seeded records | PARTIAL — add and reset not tested |
| A4 Roles and permissions | role guard tests only | NOT RUN |
| A5 Create classes | classes page reachable; API proven on PG16 | PARTIAL |
| A6 Import learners | none | NOT RUN |
| A7 Timetable | none | NOT RUN |
| A8 Fees and balances | `attendance-finance` and `school-admin-modules` finance figures | PARTIAL — no charge or payment flow |
| A9 Take a payment | blocked: no Daraja credentials | NOT RUN |
| A10 Reports and subscription | `routes-crawl` reaches analytics pages | PARTIAL — no data assertions |
| P1 Manage institutions | `school-admin-modules` platform destinations reachable | PARTIAL — suspend and restore not tested |
| P2 Manage subscriptions | none | NOT RUN |
| P3 Monitor platform | `/actuator/health` = UP on PG16 | PARTIAL — no dependency-failure view |
| P4 Feature flags | none | NOT RUN |
| P5 Support workflow | none | NOT RUN |
| P6 Audit log | none | NOT RUN |
| P7 Incident console | no console exists | NOT RUN |

## 3. Scenario coverage actually exercised

| Scenario | Exercised | Where |
|---|---|---|
| Successful completion | Yes | All 52 tests |
| Invalid input | Yes | Wrong password, exam replay, duplicate class (API), CSRF |
| Missing permissions | Yes | Learner/teacher guards, foreign ward, foreign class (API) |
| Empty state | Yes | Finance dashboard with honest zeros |
| Network interruption | Yes | `offline.spec.ts`, 2 tests |
| Duplicate requests | Yes | Exam replay 409, duplicate class 409 |
| Session expiry | Partly | Logout and cookie clear; no token-expiry test |
| Recovery and retry | Partly | Reconnect and sync |
| Cross-institution access | Yes | Roster 404 on PG16; foreign ward in browser |
| Mobile presentation | Yes | `exhibition` mobile views test |

## 4. Definitions kept for future runs

| # | Journey | Code path | Scenarios still needed |
|---|---|---|---|
| L7 | Submit an assignment | `/assignments` | duplicate submit, large file, resubmission |
| G2 | Verify identity | link lifecycle | expired link, wrong learner |
| G4 | Manage consent | `/privacy` | withdraw consent, effect on access |
| G8 | Exercise data rights | `/api/privacy/erasure` | self-erasure, re-login fails, audit row |
| T4 | Enrol learners | `/classes` | other-school learner 404 in the UI, empty list |
| T6 | Create a learning activity | `/teacher/lessons` | AI down, long text, save twice |
| T7 | Create and mark an assignment | `/teacher/assignments` | late submission, regrade, large class |
| A2 | Verify the institution | `InstitutionController` | unverified state, re-submission |
| A4 | Set roles and permissions | staff API | last-admin removal must refuse |
| A6 | Import learners | `/school/import` | bad CSV, duplicate admission number, 1,000 rows |
| A7 | Set a timetable | `/teacher/timetable` | teacher clash 409, room clash |
| A9 | Take a payment | `/school/payment` | needs Daraja credentials |
| P2 | Manage subscriptions | `/api/billing` | plan change, cancel, invoice |
| P4 | Configure flags | `/api/admin/flags` | flag off mid-session |
| P5 | Support workflow | `/api/support` | ticket without school, escalation |
| P6 | Inspect audit log | `/api/admin/audit` | filter, tamper attempt |
| P7 | Access and incidents | staff + audit APIs | no incident console exists |

## 5. Fixed items re-checked

| Item | State | Evidence |
|---|---|---|
| EL-NEW-02 sender-only messaging | **Fixed** | `MessageController` saves `userId = recipient.id` with `senderId`; both inboxes; browser round-trip passes |
| EL-F-007 class creation | **Fixed** | `POST /api/attendance/classes`; 201, 409 and cross-tenant 404 executed on PostgreSQL 16.9 |
| Guardian revocation | Fixed earlier | 13/13 tests in the backend suite |

## 6. Known gaps this matrix exposes

1. No incident console for the platform administrator (P7).
2. Messaging is in-app only; no push or SMS channel.
3. No per-learner erasure path (G8 covers account level only).
4. Automated axe scans pass on 7 screens; that is not WCAG 2.1 AA conformance.
5. Guardian onboarding is admin-mediated; say so in the school agreement.
6. Assignment submission (L7) has no browser evidence at all.

## 7. Reproduce

```bash
cd frontend
E2E_BACKEND_PORT=8090 E2E_FRONTEND_PORT=3100 npx playwright test
```
Playwright starts the backend boot JAR (dev profile, H2) and the Next dev server on :3100. Screenshots
are captured on failure only; a failed run writes a trace to `frontend/test-results/`.
