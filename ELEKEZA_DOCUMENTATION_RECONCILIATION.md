# Elekeza — Documentation Reconciliation (Sprint 2)

**Date:** 2026-12-14
**Scope:** Root `README.md` and the maintained documentation set in `docs/`
**Status:** Corrected. Historical audit and evidence files were left unchanged as evidence and are
flagged where they still contain superseded claims.

---

## 1. What was wrong

The audit found documentation that overstated readiness and repeated claims the code could not support.

| # | Claim found | Reality | Correction |
|---|---|---|---|
| 1 | "READY FOR CONTROLLED PILOT" (README, roadmap) | No pilot approval; dataset absent; AI and external delivery unverified; browser journeys not previously demonstrated end to end | Status changed to **CONTROLLED DEMONSTRATION ONLY — not approved for pilot**, with the withdrawal stated |
| 2 | A 28-CSV / 5,787-learner / 869-teacher dataset | **0 CSV files** exist in the repository | README readiness table says the corpus is **Not present**; claim withdrawn |
| 3 | `superadmin@elekeza.app / superadmin123` listed as a dev login | Dev seed does not create it; login returns **401** | Replaced with `schooladmin@elekeza.app / schooladmin123` and platform `admin@elekeza.app / admin123`, plus a warning that demo accounts are dev-only |
| 4 | Messaging described as sender-only with the recipient never receiving (EL-NEW-02 "open") | Messages are recipient-addressed with `senderId` recorded (V17); tests pass | Marked **fixed**, with the honest limit that SMS/email/push delivery is mock-only |
| 5 | Class creation described as seed-only with no API (EL-F-007 "open") | `POST /api/attendance/classes` plus enrolment endpoints exist and are wired to the Classes screen | Marked **fixed**; attendance still needs an existing class |
| 6 | Test counts 410 backend / 84 frontend / 606 AI | 433 backend / 101 frontend / 603 AI offline (2026-12-14) | Updated in roadmap, development handbook and security doc |
| 7 | `/auth/csrf` documented as POST | It is **GET** | Corrected in the data/API reference |
| 8 | AI service health at `/ai/health` | The service exposes `/health` | Corrected in the data/API reference |
| 9 | Migrations and schema described through V21 | V22 adds `learner_profiles.grade_level` | Migration lists and diagrams updated to V1–V22 |
| 10 | Backend local prod port documented as 8097 | No `server.port` reads `PORT`; the app binds 8080 | Corrected to 8080, with the `PORT` caveat |
| 11 | "Fresh-DB gate: 21/21 on PostgreSQL 16.9" presented as current | Sprint 2 ran 22/22 on **PostgreSQL 15.17**; PG16 was not re-run | Stated explicitly as PG 15.17 today, 16.9 historical/unverified |
| 12 | AI capabilities described without qualification | Offline/mock paths are tested; a live provider key is absent and live quality/safety is unverified | README readiness table and roadmap mark real AI as **Unverified**, r3 authorization pending |
| 13 | Deployment described as verified | Config exists; no deploy, TLS or live M-Pesa/Daraja evidence was produced in Sprint 2 | Marked **Planned / unverified** |

## 2. Implemented / incomplete / planned / unverified

The README now opens with a readiness table using exactly these categories:

- **Implemented and verified:** builds, 22 migrations on real PostgreSQL, backend/frontend/AI-offline
  suites, auth/roles/tenant isolation/CSRF, learner CSV import.
- **Implemented (browser-demonstrated):** school administration, classes, attendance, assessments,
  reporting, learner home/profile, guardian views, in-app messaging.
- **Incomplete / mocked:** SMS, email, push, storage, M-Pesa (mock providers), Kiswahili (partial
  dictionary), offline preference sync.
- **Planned:** transport (Safiri), marketplace, government portal, therapist portal, subscriptions,
  device MDM, per-learner deletion workflow.
- **Unverified:** real AI provider behaviour, live payments and delivery, public deployment/TLS,
  PostgreSQL 16, real-user assistive-technology validation.

## 3. Files edited

| File | Changes |
|---|---|
| `README.md` | Status withdrawal; readiness table with evidence; corrected demo accounts; dev-only credential warning |
| `docs/ROADMAP-AND-RELEASE.md` | Status; current test counts; migration level V22; EL-NEW-02 and EL-F-007 marked fixed; new IMP-01 import entry; roadmap dependencies corrected; PostgreSQL 15.17 note |
| `docs/DEVELOPMENT-AND-OPERATIONS.md` | Test counts; migration count 22; backend port 8080; frontend dev port 3000 / gate 3105; gate result |
| `docs/PRODUCT.md` | Guardian messaging status; communication row; import row; classes creation/enrolment marked implemented |
| `docs/DATA-AND-API.md` | Notifications/messaging model; `grade_level`; V22; CSRF `GET`; import limits and header rule; class endpoints; messaging endpoints and in-app-only delivery; AI `/health` |
| `docs/ARCHITECTURE.md` | Flyway V1–V22 in diagram, inventory and integrations; PostgreSQL 15.17 gate note |
| `docs/ACCESSIBILITY-AND-LEARNING.md` | Messaging status corrected to in-app Phase 1 with mock delivery |
| `docs/SECURITY-AND-PRIVACY.md` | AI test count 603 offline / 58 deselected (2026-12-14) |

## 4. Unsupported or overstated claims removed

- The learner dataset figures are no longer presented as validated data anywhere in the maintained set.
- "Pilot-ready" language is gone from the README and roadmap status.
- The dev `superadmin` login is explicitly marked broken instead of advertised.
- Test totals and migration totals were replaced with the numbers actually observed in Sprint 2.
- AI and payment/deployment claims now carry an explicit verified/unverified boundary.

## 5. Historical files left unchanged

These still contain earlier claims and must be read as historical evidence, not current truth. They
were not edited because they are audit/release artefacts:

- `docs/audit/2026-12/*` — the audit that found the problems (it already records the PG 15 caveat)
- `docs/engineering/*` — earlier engineering registers (including a PG 16.9 claim)
- `ELEKEZA_*` Sprint 1 reports, `FOUNDER_*` reports and `release-evidence/*`, `e2e-evidence/*`
- `release-evidence/system-map.md` still says class creation has no endpoint and messages are
  sender-only; `release-evidence/e2e-results.md` still marks attendance blocked by EL-F-007

**Recommendation:** archive or annotate these at the next documentation pass. Editing evidence after the
fact would weaken its value; a short "superseded by Sprint 2" banner is the safer option.

## 6. Checks

- No code was changed for this task.
- Cross-references were checked against the source: `GET /api/auth/csrf`, `GET /health` in
  `ai-elewa/main.py`, class endpoints in `ClassManagementController`, message endpoints in
  `MessageController`, and migrations V1–V22.
- The edited documents render as Markdown; no broken relative links were introduced.

## 7. Residual documentation risks

- **No automated doc test.** Claims can drift again. A CI check that greps for withdrawn phrases
  ("READY FOR CONTROLLED PILOT", "5,787", "superadmin@elekeza.app") would prevent recurrence.
- **Historical evidence conflicts** with the corrected set (see §5).
- **Deployment docs** describe Render/Netlify configuration that has not been executed in this sprint.
- **AI capability wording** is now conservative, but a live-provider evaluation is still required before
  any quality or safety claim is made.
