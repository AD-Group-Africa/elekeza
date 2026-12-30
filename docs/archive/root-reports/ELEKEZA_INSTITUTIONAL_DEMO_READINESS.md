# ELEKEZA — INSTITUTIONAL DEMO READINESS

**Date:** 14 December 2026
**Purpose:** a verified, honest demonstration plan using synthetic data only
**Classification vocabulary:** VERIFIED WORKING · VERIFIED INCOMPLETE · VERIFIED BROKEN ·
NOT IMPLEMENTED · NOT TESTED · BLOCKED BY EXTERNAL DEPENDENCY

---

## 1. What was verified

The demonstration environment was started and probed at the API level:

- Dev profile boot: `./gradlew bootRun --args='--spring.profiles.active=dev'` → `/actuator/health`
  **200**.
- Demo logins: student, teacher, guardian and school admin → **200**.
- Role-scoped reads and denials: **18 checks**, 17 passed.
- Journey probes: **25 checks**, all passed.
- Synthetic CSV import: **10 learners created, 0 failed**.
- School registration: **201**, and the new administrator signed in.

**What was not done:** no browser was opened. No screenshot was taken. No page was clicked. The
visual demonstration below must be rehearsed in a browser before it is shown to an institution.

---

## 2. Demonstration accounts

These accounts are created by the **dev** profile only. They are not available on a production
host, and demo seeding is refused outside `dev`/`test`.

| Role | Email | Password | Verified |
|---|---|---|---|
| Learner | `student@elekeza.app` | `student123` | Login 200 |
| Teacher | `teacher@elekeza.app` | `teacher123` | Login 200 |
| Guardian | `parent@elekeza.app` | `parent123` | Login 200 |
| School administrator | `schooladmin@elekeza.app` | `schooladmin123` | Login 200 |
| Platform administrator | `admin@elekeza.app` | `admin123` | Login 200 |
| Second guardian (sibling role) | `sibling@elekeza.app` | `sibling123` | Seeded; not probed |
| Third guardian (caregiver role) | `caregiver@elekeza.app` | `caregiver123` | Seeded; not probed |

**Documentation defect:** the root README also lists `superadmin@elekeza.app / superadmin123`.
The dev profile does not create that account — a live login returned **401**. Use
`admin@elekeza.app` for the platform-admin view and correct the README later.

**Role definitions shown in the demo**

| Role | Sees | Cannot see |
|---|---|---|
| Learner | Own lessons, quizzes, exams, assignments, progress, tutor, fees | Any other learner; school admin surfaces |
| Guardian | Linked wards only: today view, progress, digest, reports, schedule, fees, messages | Other children; school admin surfaces |
| Teacher | Own institution's learners, assignments, attendance, content, analytics | Another institution; platform admin |
| School administrator | Own institution: learners, staff, classes, attendance, finance, analytics | Other institutions; platform-level overview |
| Platform administrator | All institutions, audit log, platform overview | — (superuser, demo only) |

Everyone is a fictional person. `admin@elekeza.app` is a platform ADMIN created by the finance seed
in the dev profile; it is not a school administrator.

---

## 3. Sample records available

| Record | Source | State |
|---|---|---|
| Learner "Juma Ali", SNE DYSLEXIA, one completed lesson, 80 % quiz score | Dev seed (`DataInitializer`) | Verified live |
| Lesson "The Water Cycle" with quiz and one completed attempt | Dev seed | Verified live (lesson 200, quiz start 200) |
| Published exam "Science Check: The Water Cycle" | Dev seed | Exam list 200 live |
| Guardian links: parent, older sibling, caregiver to Juma | Dev seed | Ward list live |
| 3 classes, attendance and one payment | Dev seed (`AttendanceFinanceSeed`) | Seeded; not exercised live |
| 10 fictional learners and their guardians | `demo-data/synthetic-learners.csv` | Imported live 10/10 |

Optional richer population: set `SHOWCASE_SEED=1` before the dev boot. It creates 1 admin,
7 teachers, 30 learners, 15 guardians, 13 lessons, quizzes, assignments, quiz history and
notifications. It was **not** enabled in this audit, so it is untested here.

---

## 4. Sample progress reports, fees and plans

| Artefact | Available? |
|---|---|
| Learner progress dashboard (completed lessons, quizzes, recent activity) | **Yes** — API 200; screen exists |
| Guardian ward report and daily digest | **Yes** — API 200 |
| Teacher class progress and quiz results | **Yes** — API 200; screens exist |
| School analytics and attendance summary | **Yes** — API 200 |
| Printable or exportable report | **No** — there is no export |
| Individualised learning plan (ILP/IEP) | **No** — `/teacher/plans` is a "Coming Soon" page; no data model |
| Fee statement and receipt | Screen and mock payment chain exist; live finance not exercised here |

---

## 5. Recommended 20-minute walkthrough

Rehearse this once in a browser on the demonstration machine.

### Minute 0–3 — School administrator

1. Sign in as `schooladmin@elekeza.app`.
2. Open **Dashboard** and show the institution overview.
3. Open **Staff Accounts**: the teacher account exists; creating a staff member returns a one-time
   password once.
4. Open **Import Learners** and upload `demo-data/synthetic-learners.csv`. Show the result panel:
   10 added, 0 failed, and the one-time learner/guardian credentials.
5. Open **Classes** and show a class with enrolled learners.

### Minute 3–7 — Teacher

6. Sign in as `teacher@elekeza.app`.
7. Open **Students**, then a learner's progress and learning-support summary.
8. Open **Lessons** and one lesson; show the adapted view.
9. Open **Attendance** and show a register.
10. Open **Quiz Results** and show per-question results for the seeded attempt.

### Minute 7–12 — Learner

11. Sign in as `student@elekeza.app`.
12. Show the home screen, the "Continue learning" action and the completed lesson.
13. Open a lesson; turn on read-aloud if the browser has a voice (state that TTS is browser-based).
14. Start the quiz, answer one question, and show that the answer key is not exposed.
15. Open **How I Learn** and change one preference; show the lesson adapt.

### Minute 12–16 — Guardian

16. Sign in as `parent@elekeza.app`.
17. Show the ward list (one child only), the Today view, the digest, progress and reports.
18. Show that a second guardian (sibling) is a separate authorised adult.

### Minute 16–20 — Administrator and honesty close

19. Sign back in as the school administrator and show analytics and the audit log (as platform
    admin, `admin@elekeza.app`).
20. Close by naming the limitations in §7 openly.

---

## 6. Demonstration environment

```bash
# Terminal 1 — backend, H2 in-memory, seeded demo accounts
cd backend && ./gradlew bootRun --args='--spring.profiles.active=dev'

# Terminal 2 — frontend
cd frontend && npm run dev
# open http://localhost:3000
```

Optional AI service (only needed if you want to show the internal-key failure honestly):

```bash
cd ai-elewa && ./venv/Scripts/python.exe -m uvicorn main:app --host 127.0.0.1 --port 8000
# requires AI_PROVIDER and AI_API_KEY in ai-elewa/.env
```

Data disappears when the backend stops, because the dev database is H2 in memory. That is a
feature for a demonstration: nothing persists.

Automated demo checks:

```bash
bash scripts/audit-2026-12-smoke.sh      # demo logins, role reads, CSV import, privacy
bash scripts/audit-2026-12-journeys.sh   # 25 journey probes across five roles
```

Expected result: smoke 19 pass / 1 fail (the absent `superadmin` account); journeys 25 pass.

---

## 7. Known limitations — say these openly

1. **Learning plans do not exist.** Do not show `/teacher/plans` as a delivered feature.
2. **No data export.** Reports cannot leave the screen as PDF or CSV.
3. **AI is deterministic in this environment.** Live model output requires a provider key and was
   not demonstrated here.
4. **Text-to-speech is browser-based** and was not tested in this audit.
5. **Kiswahili is a partial word dictionary**, not a translation feature.
6. **SMS, email, M-Pesa and cloud storage are mock providers.** No message or payment leaves the
   machine.
7. **Password reset needs SMTP** to work for a real user.
8. **The demonstration data is fictional.** No real child is represented.
9. **The repository state is uncommitted**; the demo runs the working tree, not a tagged release.
10. **Individual screen quality was not visually reviewed** in this audit.

---

## 8. Not ready for real-world deployment

| Feature | Why |
|---|---|
| Real learner records | No legal review, no per-learner deletion, no data export |
| Real account recovery | Reset email is inert without SMTP |
| Real fees and receipts | M-Pesa credentials and edge verification are missing |
| Guardian messaging by SMS/email | Mock providers only |
| AI-assisted lesson generation with a real model | No key; model identifier unverified |
| Individualised learning plans | Not implemented |
| Multi-instance deployment | Rate limiting is in-process; Redis is unused |
| Native mobile app | Only a Capacitor wrapper; not built or tested |
| USSD / feature-phone access | Not implemented |

---

## 9. Findings register

| ID | Finding | Classification |
|---|---|---|
| DM-01 | Demo accounts for learner, teacher, guardian, school admin, platform admin | VERIFIED WORKING |
| DM-02 | README `superadmin@elekeza.app` demo account | VERIFIED BROKEN (documentation) |
| DM-03 | Synthetic CSV import during a demonstration | VERIFIED WORKING (10/10) |
| DM-04 | Live school registration during a demonstration | VERIFIED WORKING (201 + login) |
| DM-05 | Role-scoped screens and denials | VERIFIED WORKING (API level) |
| DM-06 | Visual walkthrough in a browser | NOT TESTED |
| DM-07 | Learning plans artefact | NOT IMPLEMENTED |
| DM-08 | Exportable progress report | NOT IMPLEMENTED |
| DM-09 | Richer showcase population (`SHOWCASE_SEED=1`) | NOT TESTED |
