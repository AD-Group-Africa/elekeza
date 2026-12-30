# Elekeza

**Inclusive learning & education infrastructure.**

Elekeza ("to understand" in Swahili) is an inclusive learning and education infrastructure platform. It
helps learners access learning in ways that work for them, while connecting learners, guardians,
teachers and schools around meaningful educational progress.

One-sentence definition:

> Elekeza is an inclusive learning and education infrastructure platform that helps learners access
> learning in ways that work for them while connecting learners, guardians, teachers, and schools
> around meaningful educational progress.

**Status:** DEMO-READY locally (feature-complete, integration pending) — **not approved for pilot or
production**. Pilot needs a live host, SMTP, a PostgreSQL 16+ gate, backups with a restore drill, and
a child-data legal review.
**Last verified:** 2026-12-30 (branch `consolidation/2026-11-19`, HEAD `6247791`): backend tests
(492), frontend typecheck/unit/build, offline AI tests, and the Playwright browser suite. PostgreSQL
16+ and live provider checks were not run in this verification.

### Readiness at a glance

| Area | State | Basis |
|---|---|---|
| Builds, migrations, unit/integration tests | **Implemented and verified** | Backend 492/492, frontend 101/101 + build (61 pages), AI 574 offline (58 live deselected), Playwright 52 passed, 1 flaky retry caused by a disk-full trace write (2026-12-30); PostgreSQL clean-DB gate last passed on PG 15.17 (2026-12-19) |
| Auth, roles, tenant isolation, CSRF | **Implemented and verified** | Backend suite + tenancy tests + browser login |
| Learner CSV import | **Implemented and verified** | Grade/SNE/guardian fields persisted; invalid rows rejected with reasons; 13 regression tests |
| School administration, classes, attendance, assessments, reporting | **Implemented** | Screens and APIs exist; browser demonstration recorded in the Sprint 2 report |
| Guardian/teacher messaging | **Implemented (Phase 1)** | Recipient-addressed with sender recorded; **delivery is in-app only** — SMS/email/push are mocked |
| Learner dataset (28 CSV / 5,787 learners) | **Not present** | No such corpus exists in this repository; the claim is withdrawn |
| Real AI provider | **Unverified live** | Offline/mock paths and fail-closed behaviour tested; live-provider quality and safety are not verified |
| M-Pesa, SMS, email, storage | **Implemented, not live-verified** | Provider code and unit tests exist; mocks are the default and no live transaction or delivery evidence exists |
| Deployment (Render, Netlify, VPS) | **Planned / unverified** | Config committed; deploy pipeline, TLS and live environment not executed |
| Kiswahili, offline sync, transport (Safiri), marketplace, government portal | **Planned / partial** | Kiswahili is a partial dictionary toggle; the rest are roadmap items |
| PostgreSQL 16 specifically | **Not re-verified in this pass** | The 16.9 claim is historical; the latest passing gate used PostgreSQL 15.17 (2026-12-19) |

See [`ELEKEZA_SPRINT2_MASTER_REPORT.md`](ELEKEZA_SPRINT2_MASTER_REPORT.md) for the full evidence,
including what was **not** verified.

---

## 1. What Elekeza is

Elekeza is **not** merely an AI tutor, LMS, ERP, chatbot or assistive-technology demo. It is the
combination of **accessible learning + learner support + school operations + guardian connection +
educational intelligence** — with the learner at the center, never dissolved into school software.

**What Elekeza is NOT (scope guards):** it does not diagnose disabilities, does not replace teachers,
guardians, therapists or medical professionals, and does not make clinical claims. Safiri (transport)
is a separate product and is intentionally absent from this codebase.

### Who it serves

| Audience | Primary space |
|---|---|
| **Learner** (student, Grade 4–6 first) | Learner home, lessons, quizzes, exams, assignments, progress, How I Learn, Elekeza Assist |
| **Guardian** | Guardian dashboard (ward-scoped Today view), progress, fees, communication |
| **Teacher** | Class/students, assignments, attendance, learning-support summaries |
| **School admin** | Own-institution operations: learners, staff, classes, finance, settings |
| **Platform admin** | Cross-institution platform administration |

Relationship models supported: **A** independent learner, **B** learner + guardian, **C** school +
teacher + guardian around the learner (the core ecosystem).

---

## 2. Major capabilities

- **Learning:** content upload (text / PDF / DOCX) → AI simplification into lessons with sections and
  key terms → server-scored quizzes, exam engine (timer, autosave, immutable submission, attempt
  limits), assignments with resubmission + grading, progress and gamification.
- **Accessibility / assistive technology:** per-learner presentation profile (How I Learn: density,
  text size, contrast, explanation style, example frequency, visual support, read-aloud);
  deterministic curriculum-safe adaptation (original / clearer / step_by_step / spaced / detailed);
  TTS read-aloud (Web Speech API); 40+ accessibility toggles (OpenDyslexic, high contrast, calm mode,
  focus mode, reading ruler/toolbar); WCAG 2.1 AA-oriented controls (skip links, aria-current, focus
  rings, reduced motion, semantic HTML, no colour-only meaning).
- **Guardian:** ward links with lifecycle (expiry / revocation), ward detail (progress, attendance,
  assignments evidence, fees), daily digest, in-app notifications with deep links.
- **School operations:** institution registration, CSV learner import (+ guardian linking, one-time
  credentials surfaced to school), staff management (one-time temp password, seat limits), attendance
  register, fee structures → charges → M-Pesa payments → allocations → receipts, curriculum hierarchy,
  timetable with conflict detection, analytics.
- **Platform:** JWT cookie auth + CSRF double-submit + login rate limiting, server-side tenancy on every
  scoped call, audit logging, feature flags, devices/billing/country configs.

---

## 3. Technology stack

| Layer | Technology |
|---|---|
| Frontend | Next.js 16 (App Router, webpack builds), React 19, TypeScript, Tailwind CSS 3, next-pwa, Capacitor 8 (Android shell config), axios, TanStack Query, recharts |
| Backend | Kotlin / Spring Boot 3.2, Java 17 (Docker) / 21 (local), Flyway (V1–V23), JJWT, Bucket4j, PDFBox/POI, OpenCSV |
| AI service | Python / FastAPI, 4-stage pipeline (profile → simplify → verify → concepts), 4 LLM providers (Groq, OpenAI, Anthropic, Google), FastAPI + httpx |
| Database | PostgreSQL 16 (production), H2 in PostgreSQL mode (dev/tests) |
| Cache / infra | Redis (compose; provisioned, not yet consumed by backend code), nginx, Docker Compose, Render + Netlify deployment targets |

---

## 4. Repository structure

```text
Elekeza/
├── backend/        Kotlin/Spring Boot API — JWT auth, RBAC, tenancy, all business domains, Flyway V1–V23
├── ai-elewa/        FastAPI AI service — 4-stage pipeline, 4 LLM providers, X-Internal-Key auth, fail-closed
├── frontend/       Next.js PWA — App Router, feature folders, PWA runtime caching, Capacitor Android shell
├── infrastructure/ nginx templates + TLS override
├── scripts/        db-backup.sh, db-restore-drill.sh, staging-gate.sh
├── docs/           The eight-file maintained documentation set (this README links here)
├── e2e-evidence/   E2E screenshots / videos / logs / DB verifications
├── release-evidence/ release readiness evidence
├── artifacts/      audit artefacts, exhibition material
└── backups/        local DB dumps / stashes / mirrors (never pushed)
```

---

## 5. Local setup and startup

Prerequisites: Java 17 (JDK), Node 20+, Python 3.11+ (AI service), Docker (optional PostgreSQL/Redis).

```bash
# Backend on H2, mock AI, demo data auto-seeded
cd backend && ./gradlew bootRun --args='--spring.profiles.active=dev'
# -> http://localhost:8085

# Frontend
cd frontend && npm install && npm run dev
# -> http://localhost:3000  (rewrites /api/* to :8085)

# AI service (only for AI_CLIENT_TYPE=real)
cd ai-elewa && python -m venv venv && ./venv/Scripts/activate && pip install -r requirements.txt && uvicorn main:app --port 8000
```

Demo accounts (dev profile only; `DEMO_SEED_ENABLED`): learner `student@elekeza.app / student123`,
teacher `teacher@elekeza.app / teacher123`, guardian `parent@elekeza.app / parent123`,
school admin `schooladmin@elekeza.app / schooladmin123`, platform admin `admin@elekeza.app / admin123`.
`superadmin@elekeza.app` is **not** seeded in the dev profile — login returns 401. Do not use it as a
demo credential. All demo accounts (and their passwords) are development-only and must never be
seeded into a production database.

---

## 6. Documentation

The maintained documentation set is **eight files** — no more:

| # | File | Purpose |
|---|---|---|
| 1 | [`README.md`](README.md) | This file — project entry point |
| 2 | [`docs/PRODUCT.md`](docs/PRODUCT.md) | Vision, users, product modules, workflows, requirements, boundaries |
| 3 | [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | System architecture, services, components, data flows, decisions |
| 4 | [`docs/DATA-AND-API.md`](docs/DATA-AND-API.md) | Database model, migrations, API contracts, relationships |
| 5 | [`docs/SECURITY-AND-PRIVACY.md`](docs/SECURITY-AND-PRIVACY.md) | Auth, authorization, guardian permissions, privacy, threat model |
| 6 | [`docs/ACCESSIBILITY-AND-LEARNING.md`](docs/ACCESSIBILITY-AND-LEARNING.md) | Assistive tech, accessibility, learning experience, inclusive design |
| 7 | [`docs/DEVELOPMENT-AND-OPERATIONS.md`](docs/DEVELOPMENT-AND-OPERATIONS.md) | Local setup, env, testing, troubleshooting, ops |
| 8 | [`docs/ROADMAP-AND-RELEASE.md`](docs/ROADMAP-AND-RELEASE.md) | Milestones, release gates, outstanding work, roadmap |

---

## 7. Quick verification

```bash
# Backend
cd backend && ./gradlew test          # backend suite

# Frontend
cd frontend && npx tsc --noEmit && npx vitest run && npm run build

# AI service offline (no running server needed)
cd ai-elewa && python -m pytest tests -m "not live and not live_full" --ignore=tests/test_edge_cases.py
# test_edge_cases.py calls a separately running HTTP service on :8000; boot it
# first (uvicorn main:app --port 8000) or ignore that module as above. Do not
# use `-m "not live"` alone: it overrides pytest.ini's `not live_full` default
# and pulls in 55 provider-dependent live_full tests.

# One-shot release gate
bash scripts/staging-gate.sh
```

---

## 8. Related

- [Product](docs/PRODUCT.md) · [Architecture](docs/ARCHITECTURE.md) · [Data & API](docs/DATA-AND-API.md)
- [Security & Privacy](docs/SECURITY-AND-PRIVACY.md) · [Accessibility & Learning](docs/ACCESSIBILITY-AND-LEARNING.md)
- [Development & Operations](docs/DEVELOPMENT-AND-OPERATIONS.md) · [Roadmap & Release](docs/ROADMAP-AND-RELEASE.md)
