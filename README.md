# Elekeza

**Inclusive learning and education infrastructure for Africa.**

Elekeza helps learners access learning in ways that work for them. It connects learners, guardians, teachers and schools around real educational progress. The learner is at the centre.

**Status (2026-12-30, branch `consolidation/2026-11-19`):** engineering baseline complete for founder review. The backend, frontend, AI and PostgreSQL staging checks pass locally. The browser E2E suite could not be completed in this pass because the host disk is full. External integrations, hosting and legal approvals are pending. **Not pilot-ready and not production-ready.**

**Documentation:** all maintained documentation lives in [`docs/`](docs/README.md). Start with [`docs/FINAL_DELIVERY_REPORT.md`](docs/FINAL_DELIVERY_REPORT.md).

## What it does

- **Learning:** upload text, PDF or DOCX content, simplify it into lessons, score quizzes on the server, run exams and assignments, track progress and mastery.
- **Accessibility:** learner presentation profile ("How I Learn"), 40+ accessibility settings, calm and focus modes, text-to-speech, step-by-step and clearer adaptations, keyboard-friendly interfaces.
- **School operations:** school registration, CSV learner import, staff provisioning, classes, attendance, timetable, fees, reports.
- **Guardian connection:** linked wards, progress, attendance, fees, in-app messages, consent controls.
- **Platform:** roles and school tenancy, audit logging, platform administration, privacy controls (consent, retention, erasure, personal-data export).
- **Channels:** USSD internal contract (disabled by default; no telecom provider connected); SMS, email, storage, M-Pesa and AI provider adapters exist with safe mock defaults.

**Out of scope:** diagnosis, therapy, clinical claims, and Safiri (a separate product).

## Stack

| Layer | Technology |
|---|---|
| Frontend | Next.js 16, React 19, TypeScript, Tailwind CSS, PWA (`next-pwa`), Capacitor 8 shell |
| Backend | Kotlin 1.9, Spring Boot 3.2.4, Java 17 target, Flyway V1–V23, PostgreSQL driver, H2 for dev and tests |
| AI service | Python, FastAPI, 4-stage pipeline, Groq / OpenAI / Anthropic / Google providers, deterministic mock |
| Database | PostgreSQL 16+ target (verified on 15.17; 16+ gate open) |

## Quick start (dev profile, no credentials)

```bash
# Backend on H2, mock AI, demo seed -> http://localhost:8085
cd backend && ./gradlew bootRun --args='--spring.profiles.active=dev'

# Frontend -> http://localhost:3000
cd frontend && npm install && npm run dev

# Optional: AI service when AI_CLIENT_TYPE=real -> http://localhost:8000
cd ai-elewa && ./venv/Scripts/python -m uvicorn main:app --port 8000
```

Dev-only demo accounts: `student@elekeza.app / student123`, `teacher@elekeza.app / teacher123`, `parent@elekeza.app / parent123`, `schooladmin@elekeza.app / schooladmin123`, `admin@elekeza.app / admin123`. Never seed demo accounts on a production database.

Synthetic import data: `demo-data/synthetic-learners.csv` (fictional records only).

## Verify

```bash
cd backend && ./gradlew test --rerun-tasks && ./gradlew bootJar
cd frontend && npm run type-check && npm test && NEXT_PUBLIC_API_URL=http://localhost:8085 npm run build
cd ai-elewa && ./venv/Scripts/python -m pytest tests -m "not live and not live_full" --ignore=tests/test_edge_cases.py
cd frontend && npm run test:e2e
bash scripts/staging-gate.sh
```

Full commands, environment variables and limits are in [`docs/operations/OPERATIONS.md`](docs/operations/OPERATIONS.md). Latest executed results are in [`docs/engineering/ENGINEERING.md`](docs/engineering/ENGINEERING.md) §6 and [`docs/FINAL_DELIVERY_REPORT.md`](docs/FINAL_DELIVERY_REPORT.md) §4.

## Repository map

```text
backend/          Kotlin / Spring Boot API
ai-elewa/         FastAPI AI service
frontend/         Next.js PWA and Capacitor Android shell
infrastructure/   nginx and TLS templates
scripts/          staging gate, backup, restore drill
docs/             maintained documentation (this is the only documentation set)
demo-data/        synthetic CSV for import demos
release-evidence/, e2e-evidence/, artifacts/   recorded evidence and artefacts
```

## Documentation map

- [docs/README.md](docs/README.md) — index, rules and archive
- [docs/architecture/ARCHITECTURE.md](docs/architecture/ARCHITECTURE.md) — system, data, security boundaries
- [docs/engineering/ENGINEERING.md](docs/engineering/ENGINEERING.md) — modules, API, AI, tests, integration contracts
- [docs/operations/OPERATIONS.md](docs/operations/OPERATIONS.md) — setup, config, build, deploy, backup, runbook
- [docs/product/PRODUCT.md](docs/product/PRODUCT.md) — product, accessibility, pilot acceptance, founder handover
- [docs/FINAL_DELIVERY_REPORT.md](docs/FINAL_DELIVERY_REPORT.md) — final report and remaining work

Superseded reports are in `docs/archive/` and are not maintained.

## Rules of evidence

Do not claim live AI, live payments, delivered SMS or email, a live USSD channel, pilot or production readiness, legal compliance, customers, contracts, revenue or approvals without new verified evidence. The claimed 28-CSV / 5,787-learner dataset is not present in this repository.
