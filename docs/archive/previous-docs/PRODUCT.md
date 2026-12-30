# Elekeza — PRODUCT

> **Authoritative product definition.** Maintained set: see the root [`README.md`](../README.md).
> Status vocabulary: **IV** implemented + verified · **INV** implemented, not fully verified · **P**
> partial · **D** designed only · **B** blocked by external dependency · **PM** post-MVP · **O** obsolete.

## 1. What Elekeza is

An **inclusive learning and education infrastructure platform** for the Kenyan CBC context: accessible
learning + learner support + school operations + guardian connection + educational intelligence, with
the learner at the center.

### Core product promise

| User | Promise |
|---|---|
| Learner | "Can I access learning in a way that works for me?" |
| Guardian | "Can I understand how my child is learning and support them?" |
| Teacher | "Can I understand this learner and teach/support them effectively?" |
| School | "Can we provide inclusive learning while managing the institution properly?" |
| Elekeza | "Can we connect these people and systems without making the learner disappear inside an ERP?" |

### Explicit non-goals / identity guards

- No diagnosis of disabilities; no clinical claims; no medical language (enforced by backend tests via
  a diagnostic-phrase blacklist on AI / summary output).
- AI never replaces teachers, guardians, therapists or medical professionals; AI never invents learner
  performance — every insight originates from stored data.
- **Safiri (transport) is a separate product** — absent from this repo by decision.
- Not an ERP with an accessibility feature attached — the learner is the center.

## 2. Target users and user groups

| Role | Their question | Their space | Current status |
|---|---|---|---|
| **STUDENT (learner)** | "Can I access learning in a way that works for me?" | Learner home, lessons, quizzes, progress, How I Learn, Elekeza Assist | IV core; some gaps below |
| **GUARDIAN** | "Can I understand how my child is learning and support them?" | Guardian dashboard (ward-scoped Today view), progress, fees, communication | IV core; in-app messaging works, external delivery is mocked |
| **TEACHER** | "Can I understand this learner and support them effectively?" | Class/students, assignments, attendance, learning-support summaries | IV core |
| **SCHOOL_ADMIN** | "Can we provide inclusive learning while managing the institution properly?" | Own-institution operations: learners, staff, classes, finance, settings | IV core |
| **ADMIN (platform)** | Cross-institution platform administration | Cross-school oversight, platform analytics | IV |

**Planned audiences:** county / national education systems, therapists, device programmes.

## 3. Learner models

```text
MODEL A — independent learner          MODEL B — learner + guardian          MODEL C — the ecosystem
   LEARNER → Elekeza                     GUARDIAN → LEARNER → Elekeza       SCHOOL ⇄ (TEACHER, GUARDIAN) ⇄ LEARNER → Elekeza
```

- **Model A (IV):** learner home is self-sufficient — Continue learning, My Assignments, quizzes,
  progress, How I Learn, Elekeza Assist.
- **Model B (IV):** guardian sees only linked wards; ward page is a Today-oriented summary (digest,
  lessons, attendance, classwork, fees) — not school ERP access.
- **Model C (IV):** institution-scoped teachers; guardian links with relationship labels
  (PARENT / CAREGIVER / OLDER_SIBLING / LEGAL_GUARDIAN / OTHER); admin links/unlinks via CSV import or
  Guardian Links panel. Guardian self-registration is intentionally absent (admin-mediated) — **P**.

## 4. Assistive technology identity

Elekeza supports different learning needs through **accessibility and personalization — never medicine**:

| Need area | How Elekeza supports it today | Status |
|---|---|---|
| Reading difficulties / dyslexia-type needs | OpenDyslexic + font scaling, spacing controls, chunked sections, TTS read-aloud, adaptation codes (CLEARER / STEP_BY_STEP / SPACED) | IV |
| Dyscalculia-type needs | Step-by-step structuring, examples-first presentation, low-distraction surfaces | IV (presentation-level) |
| Autism-related sensory/cognitive needs | Calm theme + calm mode (flat surfaces, motion ≈ 0), controlled visual complexity, predictable navigation | IV |
| Attention difficulties | One primary action per screen, focus mode, spaced presentation | IV |
| Intellectual disabilities | Simplified language via AI adaptation (validated, curriculum-preserving), larger targets, forgiving feedback | IV |
| Cerebral palsy / motor access | Large touch targets, no precision gestures, full keyboard operability, no timed lesson gates | IV |
| Language barriers | Kiswahili toggle where implemented; simplified explanations | **P** |
| Different speeds | Self-paced lessons, persistent progress, no penalty for repetition | IV |
| Different communication preferences | Read-aloud, visual support, guardian/teacher in-app messaging | **P** — Phase 1 messaging works in-app; SMS/email delivery is mock-only |

**Never claimed:** diagnosis, therapy, clinical grading, or outcome guarantees.

## 5. Feature status ledger

| Capability | Status | Notes |
|---|---|---|
| School onboarding (register → SCHOOL_ADMIN) | IV | 201, E2E act 1 |
| CSV learner import + guardian linking + one-time credentials | IV | up to 8 columns; grade, SNE type, guardian phone/email/name/relationship persisted; invalid rows rejected with reasons (Sprint 2) |
| Staff management (teachers etc., one-time temp password, reset) | IV | temp password shown once in create response |
| Content creation (text/PDF/DOCX → AI lesson) | IV | honest AI failure → raw text + clear message |
| Lessons (sections, key terms, progress) | IV | |
| Quizzes (server-scored, no key leakage, review, 409 dup) | IV | |
| Adaptive presentation (5 codes + original) | IV | deterministic; AI path validated |
| How I Learn preferences + teacher guidance + guardian summary | IV | precedence EXPLICIT > TEACHER > GUARDIAN > OBSERVED > SYSTEM |
| Assignments (teacher assign → learner list) | IV | |
| Attendance (register, history) | IV | light-theme outlier documented in UX doc |
| Guardian wards / Today digest / progress / fees / communication | IV (in-app communication); delivery mocked | messages are recipient-addressed with sender recorded (EL-NEW-02 fixed) |
| Notifications (in-app + bell) | IV | toast/notification UX clash fixed by Elekeza Assist redesign |
| Fees + M-Pesa (mock mode honest) | IV code / B live | Daraja credentials required |
| Analytics (role-scoped) | IV | |
| Elekeza Assist (floating assistant) | IV | accessible, collapsible, safe-area aware, reduced-motion, never auto-opens |
| Mobile bottom navigation | IV | |
| Classes (creation + enrolment) | IV | `POST /api/attendance/classes` and learner enrolment endpoints, wired to the Classes screen (EL-F-007 resolved); attendance still needs an existing class |
| Offline PWA reads / cached lessons | IV | offline answer queue exists; preference-write sync **PM** |
| Exams / CBT, marketplace, government portal, therapist portal, subscriptions engine | D → PM | Coming-Soon placeholders; nothing to attack |
| Google OAuth | **O** | never implemented; legacy comment only |
| Safiri | **O** | separate product |

## 6. Product boundaries

- Personal notes / learner journal: **not present** in the current codebase (no notes module, backend,
  or frontend surface). The tonight's personal-use workflow therefore runs on the existing lesson /
  quiz / progress surfaces rather than a dedicated journal.
- Payments: mock mode by default; live M-Pesa requires external credentials.
- AI: deterministic mock provider by default; real provider requires external key; AI service fails
  closed without its internal secret (P0 fixed, 2026-10-03).

## 7. Functional and non-functional requirements (current implementation)

- **Functional:** server-side scoring; duplicate-attempt 409; answer-key never returned while
  answering; progress updated transactionally with quiz completion; personalization precedence with
  409 on override; deterministic adaptation preserving source sentences; learner-scoped adaptation
  cache with cross-learner 403.
- **Non-functional:** login rate limit 5/60s → 429; CSRF double-submit on mutating endpoints (narrow
  exempt list incl. M-Pesa callback); explicit CORS allowlist with deliberate fail-fast in prod; upload
  hardening (10 MB, allow-list, path-traversal-safe storage); security headers
  (`frame-ancestors 'none'`, `nosniff`, `DENY`, `no-referrer`); no secrets in repo; honest 4xx errors.
- **Product boundaries:** no clinical claims; no therapist/medical product; no transport product; no
  public exposure of learner data.

## 8. Current vs planned implementation

| Area | Implemented | Partially implemented | Planned |
|---|---|---|---|
| Learn | lessons, quizzes, exams, assignments, progress, gamification, AI tutor | AI adaptation & tutor responses need real Groq key (deterministic mock otherwise) | adaptive learning expansion, more gamification |
| Accessibility | SNE-typed profiles, per-learner accessibility API (V13), 40+ toggles, 4-stage AI simplification, TTS | image/OCR path needs live provider; comorbid-profile prompts need live key | further cognitive profiles |
| ERP | institution registration, CSV import, staff provisioning, attendance, fees/payments, M-Pesa sandbox, timetable, curriculum (V14) | M-Pesa production, SMS/email real providers | government portal |
| Intelligence | engagement telemetry, analytics, mastery engine, competency progress (V14) | AI-generated insights (credential-gated) | predictive analytics |
| Family | guardian links lifecycle (V13), ward detail, daily digest, fees view, notifications | SMS notifications (mock today) | WhatsApp channel |
| Platform | JWT/CSRF/rate-limit, tenancy, audit, devices/billing/country (V15), feature flags (V19), privacy (V21) | production host/TLS/secrets | device MDM (Phase 7) |
