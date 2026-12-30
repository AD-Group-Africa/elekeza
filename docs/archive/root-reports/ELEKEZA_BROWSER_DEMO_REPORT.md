# Elekeza — Browser Demonstration Report

**Date:** 2026-12-14
**Method:** Real Chromium (Playwright 1.63.0, headless) against the production frontend build
(`next start`, `http://localhost:3000`) and the dev-profile backend (`http://localhost:8096`).
**Data:** Synthetic records only. The H2 dev database was recreated for this run; no production or
pilot database was touched.
**Result:** **23/23 page checks passed**, all three mutating actions succeeded, and screenshots were
captured. Two defects were found and one was fixed during the run.

---

## 1. How the run works

Script: `scripts/sprint2_browser_verify.mjs`

- Logs in through the real login form for each role (school admin, teacher, guardian, learner).
- Navigates to each screen, records HTTP status, title, `h1`, visible controls, console errors, page
  errors and any HTTP 5xx.
- Performs real actions: CSV import through the file input, class creation through the form, and a
  guardian-to-teacher message send.
- Saves a full-page screenshot per screen to `sprint2-evidence/browser/shots/`.
- Writes `results.json` and `summary.md` next to the screenshots.

A separate probe (`scripts/sprint2_probe.mjs`) recorded the exact HTTP status and body of the class and
message mutations, because the first screenshots were taken before the UI refreshed.

## 2. Results by screen

| Role | Screen | Path | Result |
|---|---|---|---|
| SCHOOL_ADMIN | School administration | `/admin` | PASS — KPIs, Students by Grade, Quick Actions |
| SCHOOL_ADMIN | Learner register | `/admin/learners` | PASS |
| SCHOOL_ADMIN | Staff management | `/admin/staff` | PASS |
| SCHOOL_ADMIN | Learner registration (CSV import) | `/school/import` | PASS — **2 students added, 0 failed**, credentials shown |
| SCHOOL_ADMIN | Class management | `/classes` | PASS — **class created**, appeared in "Your classes" |
| SCHOOL_ADMIN | Attendance | `/attendance` | PASS |
| SCHOOL_ADMIN | Finance | `/finance` | PASS |
| TEACHER | Teacher dashboard | `/teacher` | PASS |
| TEACHER | Student management | `/teacher/students` | PASS — 3 learner rows |
| TEACHER | Assessment results | `/teacher/quiz-results` | PASS — per-question results screen |
| TEACHER | Communication | `/teacher/communication` | PASS |
| TEACHER | Content creation | `/teacher/content` | PASS |
| GUARDIAN | Guardian dashboard | `/guardian` | PASS — "Today" summary |
| GUARDIAN | My Children | `/guardian/wards` | PASS |
| GUARDIAN | Learner profile | `/guardian/wards/3` | PASS — "Juma Ali", Today at a glance, attendance, quizzes, learning summary |
| GUARDIAN | Communication | `/guardian/communication` | PASS — **message sent and visible** |
| GUARDIAN | Reports | `/guardian/reports` | PASS |
| LEARNER | Learner home | `/student-home` | PASS |
| LEARNER | My lessons | `/student-lessons` | PASS |
| LEARNER | My progress | `/progress` | PASS |
| LEARNER | How I learn | `/learner/preferences` | PASS — 21 visible controls |
| SCHOOL_ADMIN | School administration at 390×844 | `/admin` | PASS — single-column cards, hamburger navigation |
| LEARNER | Learner home at 390×844 | `/student-home` | PASS |

Screenshots: `sprint2-evidence/browser/shots/01-…png` to `23-…png`, plus
`24-schooladmin-dashboard-after-import.png`.

## 3. Actions verified (not just page loads)

| Action | Result |
|---|---|
| CSV import through the browser | `POST /api/institutions/1/students/import` → **200**; UI shows "Import complete · 2 students added · 0 failed", two learner logins and one guardian login |
| Class creation through the form | `POST /api/attendance/classes` → **201** `{"id":5,"name":"Probe Blue …","gradeLevel":"Grade 4","learnerCount":0}`; class visible in the list and the toast confirms creation |
| Guardian → teacher message | `POST /api/guardian/messages` → **200** `{"status":"sent"}`; toast "Message sent!"; message appears in the thread and survives a reload |
| Imported grade displayed | Admin dashboard after import shows **Grade 4 (1)** and **Grade 5 (1)** groups for the synthetic learners, and **Unassigned (1)** only for the seeded learner who has no grade |

## 4. Defects found during the demonstration

### 4.1 Fixed: imported grade not shown to school staff

The admin dashboard grouped learners by `s.grade`, but `/api/teacher/students` never returned a grade
field. Every learner therefore appeared as "Unassigned", even though the grade was saved.

**Fix:** `StudentDto` now returns `gradeLevel`; the admin API type and dashboard use it. Re-verified in
the browser: grades 4 and 5 appear as separate groups (screenshot 24).

### 4.2 Observation: UI refresh timing after mutations

Class creation and message sending complete successfully, but the list does not always update within
the first second; the first screenshots showed the old list while the request was still settling. This
is a perceived-latency issue, not data loss: a reload or a short wait shows the new class/message.
Worth a UX pass (optimistic update or explicit refetch) before a live demo.

## 5. Console and network findings

- **6 console errors**, all the same: `GET /api/auth/me → 401` on the login page before a session
  exists. This is the auth provider's expected bootstrap probe, not a defect; it disappears after login.
- **No HTTP 5xx** responses were recorded on any screen.
- No uncaught page errors (JavaScript exceptions) were recorded.
- Login rate limiting (5 attempts per 60 s per email+IP) blocked repeated scripted runs until the
  window passed. This is protective behaviour and worked as designed.

## 6. What this proves and what it does not

**Proved:** the built application loads, authenticates all four demo roles, renders the listed screens
with real seeded/synthetic data, performs import, class creation and messaging through the UI, and
renders usable layouts at desktop and 390 px phone width.

**Not proved:**

- Recipient-side delivery of a guardian message in the browser. The guardian thread and the API tests
  cover storage/recipient addressing, but the teacher inbox was not opened in this run.
- Screen-reader, keyboard-only, high-contrast and real assistive-technology behaviour. Only a visual
  pass and the automated backend/frontend tests were run.
- Safari, Firefox, iOS or Android devices. Only headless Chromium was used.
- Production PostgreSQL or a deployed environment. The run used the dev H2 profile with demo seed data.
- Payment, SMS, email, push or AI-provider behaviour (all mocked/offline in this environment).

## 7. How to reproduce

```bash
# backend (dev, demo seed, port baked into the frontend build)
cd backend && ./gradlew bootRun --args='--spring.profiles.active=dev --server.port=8096'

# frontend (already built with NEXT_PUBLIC_API_URL=http://localhost:8096)
cd frontend && npx next start -p 3000

# browser run
node scripts/sprint2_browser_verify.mjs
```

The script creates fresh synthetic names with a run id on every execution, so repeated runs do not
collide with earlier imports.
