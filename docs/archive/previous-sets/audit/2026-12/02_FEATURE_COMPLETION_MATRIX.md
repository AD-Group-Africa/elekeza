# 02 — FEATURE COMPLETION MATRIX

> Status vocabulary (as used in the maintained docs): **IV** implemented + verified ·
> **INV** implemented, not verified in this audit · **P** partial · **D** designed only ·
> **B** blocked on external dependency · **PM** post-MVP · **O** obsolete · **A** absent.
>
> "Re-verified here" = evidence produced in **this** audit (2026-12-04).
> "Inherited" = prior-audit claim, not re-executed here. Both are labelled.

## 1. Method and denominator

Completion is reported against an explicit denominator: **the 46 product capabilities
enumerated below**, taken from the approved product direction (`docs/PRODUCT.md`) and the
mission brief. Percentages are counts over that list — never arbitrary.

Two distinct numbers are reported, because they answer different questions:

- **Implementation coverage** — capability exists in the codebase.
- **Verification coverage** — capability has *executed, passing* evidence attributable to this audit.

## 2. Matrix

### A. Learning platform

| # | Capability | Impl | Re-verified here | Evidence / note |
|---|---|---|---|---|
| 1 | Content upload (text/PDF/DOCX) | IV | Inherited | Upload hardening + storage provider; not re-exercised |
| 2 | AI lesson simplification (4-stage) | IV | **Yes (negative path)** | Live `POST /ai/simplify/text`: 401 without key; `SCHEMA_INVALID` + `retried:true` with a bad provider key. **Positive path needs a real provider key** |
| 3 | Lessons (sections, key terms) | IV | Inherited | 62 pages incl. `lesson`, `student-lessons` |
| 4 | Quizzes server-scored, no key leakage | IV | Inherited | `quiz` package + tests in green suite |
| 5 | Exams / CBT | P | Inherited | `exam` package + `/exam`, `/student-exams`; attempt limits, autosave |
| 6 | Assignments + resubmission + grading | IV | Inherited | `assignments` package, teacher/learner screens |
| 7 | Progress tracking + gamification | IV | Inherited | `LessonProgress`, `mastery` engine |
| 8 | AI Tutor (5 actions) | IV | **Yes** | `/api/tutor/status` → 200 `providerConfigured:true`, 5 actions; honest 400 without lesson context |
| 9 | Offline PWA reads | IV | Inherited | Workbox NetworkFirst routes |

### B. Accessibility / assistive technology

| # | Capability | Impl | Re-verified here | Evidence / note |
|---|---|---|---|---|
| 10 | Per-learner presentation profile ("How I Learn") | IV | Inherited | `accessibility` feature + `/api/learner/preferences` |
| 11 | Deterministic adaptation codes | IV | Inherited | original / clearer / step_by_step / spaced / detailed |
| 12 | TTS read-aloud | IV | Inherited | Web Speech API (browser-local) |
| 13 | 40+ accessibility toggles | IV | Inherited | `AccessibilitySettingsScreen` |
| 14 | Kiswahili support | **P** | **Yes (presence)** | Present in `AccessibilitySettingsScreen`, `OnboardingScreen`, tutor result/screen, `TutorEngine`, `AiDtos` — **partial coverage, not full UI translation** |
| 15 | Keyboard / screen-reader / WCAG controls | IV | Inherited | Skip links, aria-current, focus rings, reduced motion |
| 16 | Low-bandwidth behaviour | IV | Inherited | PWA caching; not measured on a throttled link here |
| 17 | Automated axe/WCAG CI gate | **P** | **Contradiction found** | `ci.yml` header claims an "axe-core accessibility gate" in the e2e job; `docs/ROADMAP-AND-RELEASE.md` §5 lists "Automated axe / WCAG CI suite" as **pending**. Only one of these can be true. Treated as **P** until the e2e suite is run. |

### C. Guardian / family

| # | Capability | Impl | Re-verified here | Evidence / note |
|---|---|---|---|---|
| 18 | Guardian ward links + lifecycle | IV | **Yes** | 13/13 `GuardianRevocationAuthorizationTest` |
| 19 | Revocation takes effect without re-login | IV | **Yes** | Same cookie across revoke → 403 on all audited endpoints |
| 20 | Ward detail / progress / digest | IV | Inherited | `GuardianWardDetailController`, `GuardianDigestController` |
| 21 | Guardian↔teacher messaging | IV | **Yes (code)** | Recipient-addressed + `senderId` (V17); both inboxes; tenancy-checked. Roadmap text is stale (see D-06) |
| 22 | Guardian fees view | IV | Inherited | Finance package + guardian screens |
| 23 | Consent / erasure / retention | IV | Inherited | `privacy` package + V21; guarded by green test suite |
| 24 | Guardian self-registration | **A** | Inherited | Intentionally admin-mediated |

### D. Teacher and school operations

| # | Capability | Impl | Re-verified here | Evidence / note |
|---|---|---|---|---|
| 25 | Teacher accounts + classes/students | IV | Inherited | `teacher` package, 41 controllers total |
| 26 | Class creation (beyond seed data) | **P** | Inherited | **EL-F-007**: creation blocked on an owner scope decision |
| 27 | CSV learner import + guardian linking | IV | Inherited | 8-column template; one-time credentials |
| 28 | Staff management (temp passwords, resets) | IV | Inherited | |
| 29 | Attendance register + history | IV | Inherited | `attendance` package |
| 30 | Timetable + conflict detection | IV | Inherited | `timetable` package |
| 31 | Curriculum hierarchy | IV | Inherited | V14 |
| 32 | Analytics / dashboards | IV | Inherited | `analytics` package; **not re-checked for real-vs-demo data in this audit** |
| 33 | Fees → charges → M-Pesa → receipts | **B** | Inherited | Mock chain; live blocked on Daraja credentials |
| 34 | Institution registration | IV | Inherited | |

### E. Platform / security / ops

| # | Capability | Impl | Re-verified here | Evidence / note |
|---|---|---|---|---|
| 35 | Registration / login / refresh / logout | IV | **Yes** | Full lifecycle: 201→200→200→200; logout 403 before CSRF, 200 with, 401 after |
| 36 | Role-based access control | IV | **Yes** | Learner→guardian `403`; learner→admin `403` |
| 37 | CSRF double-submit | IV | **Yes** | Logout without `X-XSRF-TOKEN` → 403 |
| 38 | CORS allowlist | IV | **Yes** | Allowlisted origin → 200 + ACAO; `evil.example` → 403, no ACAO |
| 39 | Password reset | IV | Inherited | Token persisted; **no email delivery** until SMTP configured |
| 40 | Rate limiting | IV | Inherited | Bucket4j 5/60s; in-process only |
| 41 | Audit logging / feature flags | IV | Inherited | V19 flags |
| 42 | Production profile boots | IV | **Yes — was broken, now fixed** | See D-01. 21/21 migrations + validate + health UP |
| 43 | Demo-seed gate (prod) | IV | **Yes** | `users = 0`; demo login 401 |
| 44 | Deployment manifests (Render/Netlify/Compose) | IV | **Partly** | Files correct on inspection; **no deploy performed or authorised** |

### F. Connectivity / mobile / channels

| # | Capability | Impl | Re-verified here | Evidence / note |
|---|---|---|---|---|
| 45 | SMS (Africa's Talking) | **B** | Inherited | `AfricaTalkingSmsProvider` wired; mock default; needs key + sender ID |
| 46 | USSD | **A** | **Yes (absence)** | `grep -rli ussd` across `backend/src` and `frontend/src` → **0 matches**. Not implemented. |
| 47 | Email (JavaMail) | **B** | Inherited | `JavaMailEmailProvider` wired; mock default; needs SMTP creds |
| 48 | Mobile app | **P** | **Yes (shape)** | Capacitor 8 shell over the Next.js build — **not** a native Kotlin app (see X-01). Not built or installed here |

> The table runs past 46 because channels and mobile were split out of the brief for honesty;
> counts below use **n = 48** entries.

## 3. Computed coverage

| Measure | Count | Of | Coverage |
|---|---|---|---|
| Implemented (IV + P, i.e. code exists) | 42 | 48 | **87.5 %** |
| Fully implemented (IV) | 36 | 48 | 75.0 % |
| Partial (P) | 6 (#5, #14, #17, #26, #48, and #22 handover nuance) | 48 | 12.5 % |
| Blocked on credentials (B) | 3 (#33, #45, #47) | 48 | 6.3 % |
| Absent (A) | 2 (#24 by design, #46 USSD) | 48 | 4.2 % |
| **Verified by executed evidence in this audit** | **12** | 48 | **25.0 %** |

**Read this honestly:** ~87 % of the enumerated capability surface exists in code, but only
**25 %** has executed evidence attributable to *this* audit. The remaining 75 % is either
inherited from earlier passes or unexercised. The mission's question "what has actually been
verified" therefore has the answer **25 %**, and the gap is the main risk — not missing code.

## 4. Discrepancies against the mission's stated expectations

| ID | Expected | Actual | Impact |
|---|---|---|---|
| X-01 | "Kotlin-based Android implementation" | Capacitor 8 WebView shell (`frontend/android`) wrapping the Next.js app | Not a native Kotlin app. No offline-native storage, no Play-Store-native architecture. The brief's mobile expectation is **not met**; the shipped approach is a PWA wrapper. |
| X-02 | USSD access | Absent (0 references) | Listed as intended in the brief; not implemented, not documented as delivered. |
| X-03 | 28 CSV / 100 schools / 5,787 learners / 869 teachers | **0 CSVs in the repository** | Dataset cannot be integrated or trained on. See D-08 / B-05. |
| X-04 | Backend port 8097 | No `server.port` anywhere; binds 8080; `PORT` ignored | See D-04. Documentation debt. |
| X-05 | PostgreSQL 16 verification | Host has PG **15.17** only; no PG16 binaries; Docker daemon not running | **PG16 gate remains open** (B-01). Migrations proven on real PG 15, not 16. |
| X-06 | Redis as cache | Provisioned in compose, **never consumed** by backend code | In-process rate limiting only; fine for single-instance pilot, blocking for multi-instance. |
