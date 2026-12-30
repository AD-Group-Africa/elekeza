# Elekeza — Final Delivery Report

**To:** Harrison Muturi, Founder and CEO, AD Group Africa.
**From:** Engineering.
**Date:** 2026-12-30.
**Repository:** `AD-Group-Africa/elekeza`, branch `consolidation/2026-11-19`, starting HEAD `505555e`.
**Delivery commit:** the commit on `consolidation/2026-11-19` that adds this report.

**Final status: A — ENGINEERING INCOMPLETE.**
The core product is implemented, builds and passes its automated suites. The documentation is consolidated. A short list of engineering items, internal validation gates and external integrations is still open. Section 13 lists every remaining task with an owner and acceptance criteria. No item below is marked complete without evidence.

---

## 1. What was the actual starting state?

| Item | Finding |
|---|---|
| Branch and tree | `consolidation/2026-11-19` at `505555e` ("feat: consolidate verified Phase I-IV baseline and delivery evidence"), in sync with `origin/consolidation/2026-11-19`, working tree clean |
| Code | Kotlin / Spring Boot backend, Next.js frontend, FastAPI AI service, Flyway V1–V23, tests and evidence from the Phase I–IV work |
| Documentation | 128 Markdown files: 25 `ELEKEZA_*.md` reports in the repository root, the eight-file set in `docs/`, and separate `docs/audit`, `engineering`, `security`, `compliance`, `commercial` and `operations` sets |
| Baseline check executed here | `backend ./gradlew test --rerun-tasks`: **492 tests, 0 failed, 0 errors, 0 skipped** in 75 suites (10m47s) |
| Measured code size | 49 REST controllers, 74 backend test classes, 23 migrations, 62 Next.js pages, 20 AI test modules, 9 Playwright specs |

### Contradictions and stale statements found

| # | Conflict | Resolution in this pass |
|---|---|---|
| 1 | The 19 December release decision says "ready for controlled pilot with conditions" and 453 backend tests. The 20 December completion report and the 30 December delivery report say "demo-ready, not pilot-ready" and 492 tests. | The later, evidence-backed position wins: **not pilot-ready**. Re-measured 492 tests before changes. |
| 2 | The 13 December founder report says PostgreSQL 16.9 was proven (21/21 migrations). The 19 and 30 December reports say only PostgreSQL 15.17 was verified and PG 16+ is open. | No PG 16 binary or container was available here. **PG 16+ is recorded as unverified**; the 16.9 claim is treated as unproven. |
| 3 | README and roadmap cite HEAD `6247791`; the branch was at `505555e`. | Corrected in the new README and docs. |
| 4 | Architecture and engineering docs cite older counts (42 controllers, 75 test classes, 69 routes). | Corrected to measured counts (before this pass: 49 controllers, 74 test classes, 62 page routes). |
| 5 | Docs say "per-learner erasure workflow missing" and "no data export endpoint"; the privacy module had account erasure but only platform `ADMIN` could erase another account. | Added school-scoped erasure and a personal-data export endpoint, with tests (§2). |
| 6 | Docs say USSD is absent; the brief asks for the internal architecture. | Added a fail-closed USSD callback, stateless menu and tests. No telecom provider is connected. |
| 7 | Docs call the 28-CSV / 5,787-learner dataset available; other reports say it is absent. | Confirmed absent. The claim stays withdrawn. |
| 8 | AI live smoke tests are reported as passed in December reports; the later delivery report says the positive live path was never shown. | No live key is present. **Recorded as unverified.** |
| 9 | Older docs say `PORT` was ignored and class creation was blocked; the code already fixes both. | Confirmed fixed in the code (`server.port: ${PORT:8080}`, class endpoints and UI). |
| 10 | Current tree secrets: older reports say a Groq key is in Git history. | No live provider key pattern was found in tracked files in this pass. The history exposure is still reported and needs owner rotation. History was not rewritten. |

---

## 2. What has been completed in this pass?

### 2.1 Engineering changes (all tested)

| # | Change | Files |
|---|---|---|
| 1 | **Personal-data export** `GET /api/privacy/export` (self; platform ADMIN for any account; SCHOOL_ADMIN for a STUDENT, TEACHER or GUARDIAN in its own school). Returns JSON with account details, learner and accessibility profiles, consent history, guardian links, lesson progress, quiz attempts, assignment submissions, in-app notifications and erasure history. Never includes passwords or tokens. `Cache-Control: no-store`; audit event `DATA_EXPORTED`. | `privacy/DataExportService.kt` (new), `privacy/PrivacyController.kt`, `auth/UserRepository.kt`, `quiz/QuizEntities.kt` |
| 2 | **School-scoped erasure** for an existing account: platform `ADMIN` may erase any other account; `SCHOOL_ADMIN` may erase only a STUDENT, TEACHER or GUARDIAN in its own school. The scope check sits in the service. | `privacy/AccountErasureService.kt`, `privacy/PrivacyController.kt` |
| 3 | **USSD internal channel** `POST /api/ussd/callback`: disabled by default, returns 503 until `USSD_ENABLED=true` and a non-blank `USSD_SHARED_SECRET`; constant-time secret check via `X-Ussd-Secret`; stateless menu (`1` persisted progress, `2` help, `0` exit); refuses unknown, inactive, shared and non-learner phone numbers. | `ussd/UssdController.kt`, `ussd/UssdMenuService.kt` (new), `config/SecurityConfig.kt`, `application.yaml` |
| 4 | Configuration templates document `USSD_ENABLED` and `USSD_SHARED_SECRET`. | `.env.example`, `docs/operations/ELEKEZA_STAGING_ENV_TEMPLATE.env` |
| 5 | Script path updated after the commercial docs moved to the archive. | `scripts/generate_revenue_charts.py` |
| 6 | New tests: 8 privacy export/erasure scope tests and 15 USSD tests (menu and controller) — 23 new tests in total. | `privacy/PrivacyExportAndErasureScopeTest.kt`, `ussd/UssdChannelTest.kt` |
| 7 | **Dependency repair:** a fresh `npm audit --omit=dev --audit-level=high` found 5 production findings (2 high in axios and es-toolkit, 1 moderate in minimatch, 2 low in tar via Capacitor CLI). `npm audit fix` (no force) updated axios to 1.23.0, tar to 8.2.3 and es-toolkit to 1.54.0, then production audit showed **0 vulnerabilities**. Typecheck, unit tests and build were re-run on the new lockfile. | `frontend/package-lock.json` |

No migration was added: the new features use existing tables. No existing migration was edited. No dependency was added.

### 2.2 Documentation consolidation

- Moved all 25 root `ELEKEZA_*.md` reports and the earlier `docs/` sets into `docs/archive/` with `git mv` (history preserved).
- Wrote six maintained documents under `docs/`: `README.md`, `architecture/ARCHITECTURE.md`, `engineering/ENGINEERING.md`, `operations/OPERATIONS.md`, `product/PRODUCT.md` and this report.
- Rewrote the root `README.md` as a short entry point that links to `docs/`.
- Updated the archive note, the old-path to new-path mapping (Appendix A) and the rules for evidence outside `docs/`.
- No document was deleted in this pass. Old files are archived, not retired. Evidence folders (`release-evidence/`, `e2e-evidence/`, `artifacts/`, `sprint2-evidence/`) and asset notes (`demo-data/README.md`, `ai-elewa/prompts/COMORBID_RULES.md`, generated `frontend/AGENTS.md`) stay where scripts expect them.

---

## 3. What has been fixed?

- Removed the documentation conflicts listed in §1 and replaced scattered reports with one maintained set.
- Closed the missing data-export capability and the school-admin gap in erasure.
- Added the missing USSD internal architecture and tests.
- Fixed a stale script path caused by the document move.
- No product behaviour outside the above was changed. No existing test was weakened or removed.

---

## 4. Verification results (executed on 2026-12-30)

| Check | Command | Result |
|---|---|---|
| Backend baseline (untouched tree) | `backend ./gradlew test --rerun-tasks` | **492 passed, 0 failed, 0 errors, 0 skipped** (75 suites) |
| New and related backend tests | `./gradlew test --tests 'com.elekeza.backend.ussd.*' --tests 'com.elekeza.backend.privacy.*'` | **37 passed**: 14 existing privacy + 8 export/erasure + 10 USSD menu + 5 USSD controller |
| Backend full suite after changes | `backend ./gradlew test --rerun-tasks` | **515 passed, 0 failed, 0 errors, 0 skipped** (78 suites, 6m48s) |
| Backend production JAR | `backend ./gradlew bootJar` | **PASS** — 110,131,501-byte JAR |
| Frontend typecheck | `npm run type-check` | **PASS** (exit 0, after dependency fix) |
| Frontend unit | `npm test` | **101 passed, 14 files** (after dependency fix) |
| Frontend production build | `NEXT_PUBLIC_API_URL=http://localhost:8085 npm run build` | **PASS** (exit 0, 61 static pages) |
| AI offline suite | `python -m pytest tests -m "not live and not live_full" --ignore=tests/test_edge_cases.py` | **574 passed, 58 deselected**, exit 0 |
| Production dependency audit | `cd frontend && npm audit --omit=dev --audit-level=high` | **0 vulnerabilities** after `npm audit fix` (before: 2 high, 1 moderate, 2 low). Full audit leaves 2 high in dev-only `parse5`/`jsdom` |
| Browser E2E | `cd frontend && npm run test:e2e` | **Not completed — host disk full (ENOSPC).** Run 1: 20 passed, 8 failed, 1 flaky, 23 did not run after the Next dev server hit ENOSPC. Runs 2 and 3: 10 and 4 tests passed, then the dev server died with the same disk error. Earlier pre-change baseline (2026-12-30): 52 passed, 1 flaky. |
| Staging gate on real PostgreSQL | `bash scripts/staging-gate.sh` | **PASS** on PostgreSQL 15.17: 23/23 migrations, prod profile, health 200, `/login` 200, synthetic register/login/read smoke, zero admin accounts |
| PostgreSQL 16+ gate | requires PG 16+ | **Not run.** Host has PostgreSQL 15.17; Docker daemon is down. Last passing gate: 15.17, 23/23 migrations (2026-12-19). |
| Docker images / compose / TLS | requires Docker daemon | **Not run.** Daemon is not available. |
| Live AI, M-Pesa, SMS, SMTP, R2, USSD gateway | requires credentials or provider | **Not run.** No credentials or provider contract exist. |
| Android build and device test | requires Android SDK and device | **Not run.** |
| Manual accessibility (keyboard, screen reader, real learners) | human review | **Not run.** |

**Browser E2E limitation.** The host C: drive reached 0 bytes free during the browser run (Windows reports 100% used). The Next dev server's Turbopack cache could not write and exited. Three attempts gave the same result; removing generated build output and a duplicate Python virtual environment only delayed the failure. The full 52-test browser suite therefore did **not** pass on this tree in this pass. Failures in run 1 are concentrated after the disk filled; test 6 (teacher students accessibility) failed once and on retry before the later crash and is not explained. Re-run the suite on a host with at least 1 GB free disk before treating browser coverage as current. This is a verification gap, not a claim that the screens are broken.

Evidence logs are in `release-evidence/final-2026-12-30-*` (ignored by Git, as intended).

---

## 5. What is now fully functional?

Verified by executed code or tests:

- Registration, login, refresh rotation, logout, password hashing, CSRF, CORS, login rate limit and role checks.
- School tenancy and object-level authorization, including cross-tenant denial and guardian link revocation without a new login.
- School onboarding, staff provisioning, CSV learner import with validation and one-time credentials; class creation and enrolment.
- Lessons, quizzes scored on the server, exams with autosave and replay protection, assignments and grading, progress and mastery; persisted rows.
- In-app guardian/teacher messaging written to the recipient with sender recorded.
- Privacy: consent history and withdrawal, retention sweeps, account erasure, **school-scoped erasure**, and **personal-data export**.
- AI service: offline pipeline, deterministic fallback, fail-closed internal auth, usage records and quotas; the backend degrades honestly when AI is unavailable.
- Platform-admin APIs for school approval, users, AI usage, reconciliation, deliveries, integration health, backups and orphan scan.
- USSD menu logic and callback security (**unit-tested only**; no live channel).
- Builds: backend JAR, frontend production build, PWA service worker output.
- Documentation: one maintained set inside `docs/` with an archive and a full mapping.

Not fully functional or not verified in this pass: browser E2E on the changed tree (host disk full), live provider delivery, live AI lessons, password reset by real email, production offline reload, Android app on a device, manual accessibility, low-bandwidth measurement, PostgreSQL 16+, Docker deployment.

---

## 6. What remains technically incomplete?

1. Platform-admin MFA.
2. Central security-event logging, error tracking and alerting.
3. Multi-instance-safe rate limiting and cache (Redis is provisioned but unused).
4. Two high advisories in dev-only `parse5` via `jsdom` (needs a jsdom major upgrade); optional replacement of the legacy `next-pwa` 5.6 layer and a production offline reload test.
5. Offline preference-write sync and a production offline reload test.
6. Full Kiswahili interface translation.
7. Self-service (guardian or learner initiated) ward-level erasure without a school admin; the current path is a request to the school admin.
8. Data export of uploaded files, AI adaptation cache and audit rows.
9. Browser tests dedicated to the newer platform-admin screens.
10. Android build and device test; low-end device and low-bandwidth test.
11. USSD provider adapter (blocked on an aggregator contract).
12. Manual accessibility audit and validation with learners, educators and specialists.
13. A full check that every report or chart excludes demo data and shows persisted data only.

---

## 7. What requires external integration?

| Integration | Why | Built | Missing | Owner |
|---|---|---|---|---|
| Hosting with TLS (Render + Netlify or compose host) | Run the system for a school | Blueprints and compose files | Host, domain, DNS, TLS, secrets, deploy approval | Founder authorises; engineering deploys |
| PostgreSQL 16+ | Target database | Driver, Flyway, validate | A 16+ instance and one clean gate | Engineering + host |
| SMTP | Password reset and notices | JavaMail provider, delivery records | Host, port, user, password, verified sender | Founder supplies; engineering verifies |
| AI provider key | Real AI lessons and tutor | Pipeline, quota, fail-closed auth | Key, live round-trip, written approval of the auth fix | Founder supplies; engineering verifies |
| M-Pesa / Daraja | Fee payments | Payment states, idempotent callback, reconciliation | App approval, credentials, HTTPS callback, edge signature check | Founder + Safaricom |
| Africa's Talking SMS | Guardian and teacher notices | Provider, delivery ledger, DLR | Key, username, sender ID | Founder supplies |
| Cloudflare R2 | Durable uploads | S3 client, presigner, tenant keys | Account, bucket, keys | Founder supplies |
| USSD aggregator | Feature-phone access | Callback and menu | Contract, short code, adapter, sandbox test | Founder contracts; engineering integrates |
| Observability | Detect errors and attacks | Health endpoints | Account, SDK wiring, alerts | Founder approves; engineering wires |

Detailed purpose, credentials and acceptance tests are in [PRODUCT.md §6](product/PRODUCT.md) and [ENGINEERING.md §7](engineering/ENGINEERING.md).

---

## 8. What requires founder approval?

1. Code review and approval of the delivery commit.
2. Authorisation to deploy to a pilot host (no deployment was done).
3. Hosting budget and provider choice; any recurring cost.
4. SMTP, AI, SMS, R2 and Daraja accounts and credentials.
5. Payment position: live M-Pesa, manual invoicing, or fees outside the product.
6. Price, contract terms, pilot school selection and go-live.
7. Legal and data-protection review: DPIA, ODPC registration, school DPA, guardian consent, privacy notice (counsel).
8. Named incident, support and data-protection contacts.
9. Business model, pricing, revenue, company structure, cap table, equity, investment and financial projections — none of these were decided in this work.
10. Whether to contract a USSD aggregator and which provider.

No merge to `main`, no production deploy, no force-push and no external commitment was made.

---

## 9. What are the deployment requirements?

- Founder-approved commit on a branch, then a tag for the release.
- A host for the backend, AI service and frontend, plus a managed PostgreSQL 16+ database; or one Docker host.
- Domain, DNS and TLS; secure cookies on; HSTS on only after HTTPS is confirmed.
- Secrets set on the host: database, JWT, AI internal secret, CORS origin, frontend URL. Never in Git.
- Demo seed off; production guard requires real AI, email, SMS, storage providers and live M-Pesa. Decide whether the pilot runs on the dev-grade local host or on a production-configured host with real providers.
- Fresh database gate: 23/23 migrations, Hibernate validate, health UP, zero demo accounts.
- Keep-alive cron on hosting tiers that sleep.
- A backup schedule, offsite encrypted copy and one restore drill on the host.
- Runbook walkthrough and named incident contacts.

Command-level steps are in [OPERATIONS.md §6](operations/OPERATIONS.md).

---

## 10. What are the operational requirements?

- Monitoring: health checks, log review, error alerting (once wired) and a response owner.
- Backups: scheduled dump, offsite copy, monthly restore drill.
- Security updates: review dependencies each release; rotate the provider key exposed in old Git history.
- Support: school support contact, response times, training for school admins, teachers and guardians.
- Data governance: consent capture, retention sweeps, export and erasure procedure, access review.
- Incident response: policy draft exists in the compliance archive; contacts and escalation are still needed.
- USSD: disabled by default; activate only after a provider contract and adapter exist.
- Release: test, staging gate, record evidence, founder approval, tag, deploy, verify health and login.

---

## 11. What are the remaining risks?

| Risk | Severity | Mitigation / state |
|---|---|---|
| Real child data used before legal review | High | No real data was used. Do not start a pilot without the DPIA, school agreement, consent and privacy notice. |
| Password reset does not send email | High for pilot | SMTP missing; must be configured and proven before real users. |
| Exposed provider key in old Git history | High | Current tree is clean; owner must rotate the key. History rewrite needs separate owner decision and coordination. |
| Unverified PostgreSQL 16+ and Docker | Medium | Verify before hosting; PG 15.17 and the local gate are the only database evidence. |
| AI live quality and safety unverified | Medium | Keep deterministic mode labelled, or supply a key and test; fail-closed auth is tested. |
| No MFA and no central monitoring for platform admins | Medium | Limit admin accounts; add MFA and alerting before real school data. |
| Accessibility not validated with real learners | Medium | Pilot must include educator and learner validation; do not claim conformance. |
| Dev-only jsdom/parse5 high advisories | Low | Production dependency audit is clean; upgrade jsdom at the next test-tooling pass. |
| USSD channel needs a privacy and aggregator review | Low until enabled | Disabled and fail-closed by default. |
| Demo data mistaken for real data | Low | Synthetic CSV is labelled; production seed is off. |
| Browser E2E not re-verified on the changed tree | Medium | Host disk is full (0 bytes free). Re-run all 52 tests with free disk before pilot approval. |

---

## 12. What is the recommended next phase?

A short **internal closure phase** before any pilot commitment, in this order:

1. Founder reviews and approves the delivery commit.
2. Re-run the browser E2E suite on a host with at least 1 GB free disk and fix any real failure; close the internal safety items: SMTP password reset, MFA for platform admins, security event log with alerting, and the dev-only jsdom upgrade.
3. Provision a PostgreSQL 16+ host and Docker runtime; run the migration gate, compose check, TLS check, backup and restore drill.
4. Supply the AI provider key (or formally approve labelled deterministic mode for the pilot) and complete one live lesson and tutor round trip.
5. Complete the legal pack with counsel and name incident and support owners.
6. Run the manual accessibility, low-bandwidth and low-end device checks with the pilot school; then decide the pilot and the payment position.

Do not add new features before these items close.

---

## 13. Remaining tasks

| # | Priority | Task | Dependency | Owner | Acceptance criteria | Blocks pilot? |
|---|---|---|---|---|---|---|
| 1 | P0 | Rotate the provider key exposed in old Git history | Key owner | Founder / security owner | Old key revoked; new key only in the host secret store | No, but required before live AI |
| 2 | P0 | Approve the delivery commit and tag a release | This report | Founder | Reviewed commit on `consolidation/2026-11-19`; approval recorded | Yes |
| 3 | P0 | Provide a host, domain, DNS and TLS | Founder decision and budget | Founder + engineering | HTTPS health UP; login works; CORS restricted; secure cookies on | Yes |
| 4 | P0 | PostgreSQL 16+ clean database gate | A PG 16+ instance | Engineering | 23/23 migrations, validate passes, users = 0, gate log saved | Yes |
| 5 | P0 | SMTP configured and one real password reset proven | SMTP account | Founder supplies; engineering verifies | Email arrives; reset succeeds; sessions revoked; delivery row exists | Yes |
| 6 | P0 | Legal pack: DPIA, ODPC as applicable, school DPA, guardian consent, privacy notice | Qualified counsel | Founder + counsel | Signed or approved documents before real child data | Yes |
| 7 | P0 | Scheduled backup, offsite encrypted copy and restore drill on the host | Host and storage | Engineering | Restore into a clean database passes; drill recorded with date | Yes |
| 8 | P1 | Live AI key and one lesson + tutor round-trip, or written deterministic-mode approval | Provider key | Founder supplies; engineering verifies | Lesson adapted, usage row stored, bad key fails honestly | No, if mode is labelled |
| 9 | P1 | Platform-admin MFA | None | Engineering | Admin login needs a second factor; tests cover enrol, verify, failure | No, recommended before real data |
| 10 | P1 | Structured security-event log and alerting | Monitoring account or host | Engineering + founder | Auth failures, rate limits and access denials emit structured events; one alert delivered | No, recommended before real data |
| 11 | P1 | Offsite operational runbook walkthrough and named incident/support contacts | Founder | Founder + engineering | Named contacts; walkthrough recorded | Yes |
| 12 | P1 | Manual accessibility audit (keyboard, screen reader, zoom/reflow) | Pilot partner | Engineering + partner | Findings recorded; critical issues fixed | Yes |
| 13 | P1 | Low-bandwidth and production offline reload check | Host or throttled build | Engineering | Lesson opens on throttled link; queued answers sync; reload from service worker works | Yes |
| 14 | P1 | Upgrade `jsdom` to clear the 2 dev-only high advisories, then re-run unit tests; optional `next-pwa` replacement with a production offline reload test | None | Engineering | Full `npm audit` is clean; unit tests pass; offline reload verified | No |
| 15 | P1 | Docker image builds, compose start and TLS check | Docker daemon | Engineering | Images build; stack healthy; HTTPS 200; HTTP redirects | No, if deploying without Docker |
| 16 | P1 | Payment position and Daraja sandbox acceptance (if live payments are chosen) | Founder decision and Daraja credentials | Founder + engineering | One sandbox payment creates one record and receipt; duplicate and forged callbacks handled | No, if fees stay outside the product |
| 17 | P2 | USSD aggregator contract, adapter and sandbox test (if in pilot scope) | Founder decision and provider | Founder + engineering | Dial short code; progress shown; 503 when disabled; 401 without secret | No |
| 18 | P2 | Self-service guardian or learner erasure request flow | Product decision | Product + engineering | A guardian can request erasure for a linked ward; an admin completes it; audit log records it | No |
| 19 | P2 | Android shell build and device test | Android SDK and a device | Engineering | APK installs, launches, signs in, loads one lesson | No |
| 20 | P2 | Browser tests for newer platform-admin screens | None | Engineering | Screen-level tests cover approval, users, AI usage, reconciliation, deliveries, health | No |
| 21 | P3 | Full Kiswahili interface | Translation review | Product | Agreed strings translated and checked by a fluent reviewer | No |
| 22 | P3 | Real-data audit of every analytics chart | None | Engineering | Each chart checked to use persisted rows and exclude demo data | No |
| 23 | P3 | Data export of uploaded files, adaptation cache and audit rows | None | Engineering | Export lists and includes the remaining personal-data classes or states why not | No |
| 24 | P3 | SMS, R2 live verification | Provider credentials | Founder supplies; engineering verifies | Sandbox SMS with DLR; R2 upload, read, delete and tenant isolation | No |
| 25 | P3 | Observability SDK wiring (Sentry / Langfuse) | Account and DSN | Founder approves; engineering wires | Test error appears; optional AI trace recorded | No |
| 26 | P1 | Re-run the full 52-test browser E2E suite on a host with at least 1 GB free disk | Free disk on the test host | Engineering | All 52 tests pass and the log is saved in `release-evidence/` | Yes |

---

## 14. Final classification

**A. Engineering incomplete.**

Why not B or C: the core product and documentation are in good shape, but the acceptance list includes items that are still open engineering or internal validation work, not only external integrations. They are: platform-admin MFA, central security logging and alerting, the PWA dependency replacement, offline reload verification, a real-data audit of analytics, the PG 16+ and Docker gates, and the manual accessibility and low-bandwidth checks. Each has an owner and an acceptance test in §13. Once those close, the classification can move to **C (engineering complete, internal validation pending)** or **B (engineering complete, external integrations pending)**.

Elekeza is **not pilot-ready and not production-ready** today. No customer, contract, revenue, approval or partnership is claimed.

---

## Appendix A — Old path to new path mapping

Every file moved in this pass was moved with `git mv`; history is preserved. Files marked "archived" are no longer maintained.

The earlier documents were consolidated by topic. The originals are in `archive/` and are not maintained.

| Old source | New authoritative document |
|---|---|
| `docs/ARCHITECTURE.md` + architecture sections of `docs/DATA-AND-API.md` | `docs/architecture/ARCHITECTURE.md` |
| `docs/PRODUCT.md`, `docs/ACCESSIBILITY-AND-LEARNING.md` | `docs/product/PRODUCT.md` |
| `docs/DATA-AND-API.md`, `docs/SECURITY-AND-PRIVACY.md`, `ELEKEZA_EXTERNAL_INTEGRATIONS.md`, `ELEKEZA_SECURITY_AND_CHILD_DATA_AUDIT.md`, `ELEKEZA_AI_READINESS_REPORT.md` and related reports | `docs/engineering/ENGINEERING.md` |
| `docs/DEVELOPMENT-AND-OPERATIONS.md`, `docs/ROADMAP-AND-RELEASE.md`, `ELEKEZA_OPERATIONS_RUNBOOK.md`, `ELEKEZA_RELEASE_CHECKLIST.md` and related reports | `docs/operations/OPERATIONS.md` |
| `docs/PRODUCT.md`, `ELEKEZA_PILOT_ACCEPTANCE_MATRIX.md`, `ELEKEZA_INSTITUTIONAL_*`, `ELEKEZA_MASTER_PRODUCTION_READINESS.md`, commercial and compliance drafts | `docs/product/PRODUCT.md` (drafts still archived) |
| `ELEKEZA_FINAL_DELIVERY_REPORT_2026-12-30.md`, `ELEKEZA_FINAL_RELEASE_DECISION.md`, `ELEKEZA_COMPLETION_REPORT.md`, audit reports | `docs/FINAL_DELIVERY_REPORT.md` |
| `README.md` | updated in place; links to the six documents above |

All moved files (moved with `git mv`; archived unless stated):

| Old path | New path |
|---|---|
| `docs/ACCESSIBILITY-AND-LEARNING.md` | `docs/archive/previous-docs/ACCESSIBILITY-AND-LEARNING.md` |
| `docs/ARCHITECTURE.md` | `docs/archive/previous-docs/ARCHITECTURE.md` |
| `docs/DATA-AND-API.md` | `docs/archive/previous-docs/DATA-AND-API.md` |
| `docs/DEVELOPMENT-AND-OPERATIONS.md` | `docs/archive/previous-docs/DEVELOPMENT-AND-OPERATIONS.md` |
| `docs/FOUNDER_DECISION_REPORT_2027.md` | `docs/archive/previous-docs/FOUNDER_DECISION_REPORT_2027.md` |
| `docs/FOUNDER_REPORT_2027.md` | `docs/archive/previous-docs/FOUNDER_REPORT_2027.md` |
| `docs/PRODUCT.md` | `docs/archive/previous-docs/PRODUCT.md` |
| `docs/ROADMAP-AND-RELEASE.md` | `docs/archive/previous-docs/ROADMAP-AND-RELEASE.md` |
| `docs/SECURITY-AND-PRIVACY.md` | `docs/archive/previous-docs/SECURITY-AND-PRIVACY.md` |
| `docs/audit/2026-12/01_MASTER_BASELINE.md` | `docs/archive/previous-sets/audit/2026-12/01_MASTER_BASELINE.md` |
| `docs/audit/2026-12/02_FEATURE_COMPLETION_MATRIX.md` | `docs/archive/previous-sets/audit/2026-12/02_FEATURE_COMPLETION_MATRIX.md` |
| `docs/audit/2026-12/03_INTEGRATION_REGISTER.md` | `docs/archive/previous-sets/audit/2026-12/03_INTEGRATION_REGISTER.md` |
| `docs/audit/2026-12/04_DEFECT_AND_REPAIR_REGISTER.md` | `docs/archive/previous-sets/audit/2026-12/04_DEFECT_AND_REPAIR_REGISTER.md` |
| `docs/audit/2026-12/05_SECURITY_AND_PRIVACY_AUDIT.md` | `docs/archive/previous-sets/audit/2026-12/05_SECURITY_AND_PRIVACY_AUDIT.md` |
| `docs/audit/2026-12/06_DATABASE_AND_MIGRATION_AUDIT.md` | `docs/archive/previous-sets/audit/2026-12/06_DATABASE_AND_MIGRATION_AUDIT.md` |
| `docs/audit/2026-12/07_TEST_RESULTS.md` | `docs/archive/previous-sets/audit/2026-12/07_TEST_RESULTS.md` |
| `docs/audit/2026-12/08_BLOCKERS_AND_DEPENDENCIES.md` | `docs/archive/previous-sets/audit/2026-12/08_BLOCKERS_AND_DEPENDENCIES.md` |
| `docs/audit/2026-12/09_PRODUCTION_READINESS.md` | `docs/archive/previous-sets/audit/2026-12/09_PRODUCTION_READINESS.md` |
| `docs/audit/2026-12/10_EXECUTIVE_COMPLETION_REPORT.md` | `docs/archive/previous-sets/audit/2026-12/10_EXECUTIVE_COMPLETION_REPORT.md` |
| `docs/audit/2026-12/DEMO_READINESS_HANDOVER.md` | `docs/archive/previous-sets/audit/2026-12/DEMO_READINESS_HANDOVER.md` |
| `docs/audit/2026-12/evidence-learner-lesson.png` | `docs/archive/previous-sets/audit/2026-12/evidence-learner-lesson.png` |
| `docs/audit/2026-12/evidence-lesson-mobile-fixed.png` | `docs/archive/previous-sets/audit/2026-12/evidence-lesson-mobile-fixed.png` |
| `docs/commercial/BUSINESS_PLAN_2027.md` | `docs/archive/previous-sets/commercial/BUSINESS_PLAN_2027.md` |
| `docs/commercial/COMMERCIAL_DOCUMENT_PACK.md` | `docs/archive/previous-sets/commercial/COMMERCIAL_DOCUMENT_PACK.md` |
| `docs/commercial/LEGAL_TEMPLATES.md` | `docs/archive/previous-sets/commercial/LEGAL_TEMPLATES.md` |
| `docs/commercial/SCHOOL_SALES_STRATEGY_2027.md` | `docs/archive/previous-sets/commercial/SCHOOL_SALES_STRATEGY_2027.md` |
| `docs/commercial/demo-presentation.html` | `docs/archive/previous-sets/commercial/demo-presentation.html` |
| `docs/commercial/financial-model.html` | `docs/archive/previous-sets/commercial/financial-model.html` |
| `docs/commercial/revenue-charts.svg` | `docs/archive/previous-sets/commercial/revenue-charts.svg` |
| `docs/compliance/POLICIES.md` | `docs/archive/previous-sets/compliance/POLICIES.md` |
| `docs/compliance/REGULATORY_AND_LICENSING_CHECKLIST.md` | `docs/archive/previous-sets/compliance/REGULATORY_AND_LICENSING_CHECKLIST.md` |
| `docs/engineering/AI_SERVICE_ASSESSMENT.md` | `docs/archive/previous-sets/engineering/AI_SERVICE_ASSESSMENT.md` |
| `docs/engineering/BLOCKERS_REGISTER.md` | `docs/archive/previous-sets/engineering/BLOCKERS_REGISTER.md` |
| `docs/engineering/CLEANUP_AND_PRESERVATION.md` | `docs/archive/previous-sets/engineering/CLEANUP_AND_PRESERVATION.md` |
| `docs/engineering/DEPLOYMENT_ASSESSMENT.md` | `docs/archive/previous-sets/engineering/DEPLOYMENT_ASSESSMENT.md` |
| `docs/engineering/DOCUMENT_VERIFICATION_2027.md` | `docs/archive/previous-sets/engineering/DOCUMENT_VERIFICATION_2027.md` |
| `docs/engineering/FEATURE_DEFECT_REGISTER.md` | `docs/archive/previous-sets/engineering/FEATURE_DEFECT_REGISTER.md` |
| `docs/engineering/JOURNEY_ACCEPTANCE_MATRIX.md` | `docs/archive/previous-sets/engineering/JOURNEY_ACCEPTANCE_MATRIX.md` |
| `docs/engineering/README.md` | `docs/archive/previous-sets/engineering/README.md` |
| `docs/engineering/RELEASE_READINESS_2027.md` | `docs/archive/previous-sets/engineering/RELEASE_READINESS_2027.md` |
| `docs/engineering/REPOSITORY_AUDIT.md` | `docs/archive/previous-sets/engineering/REPOSITORY_AUDIT.md` |
| `docs/engineering/TEST_EVIDENCE.md` | `docs/archive/previous-sets/engineering/TEST_EVIDENCE.md` |
| `docs/operations/GOVERNANCE-DECISION-REGISTER.md` | `docs/archive/previous-sets/operations/GOVERNANCE-DECISION-REGISTER.md` |
| `docs/operations/PAYMENT-DARAJA-SANDBOX-VERIFICATION.md` | `docs/archive/previous-sets/operations/PAYMENT-DARAJA-SANDBOX-VERIFICATION.md` |
| `docs/operations/PAYMENT-EDGE-ALLOWLIST-OPERATIONS.md` | `docs/archive/previous-sets/operations/PAYMENT-EDGE-ALLOWLIST-OPERATIONS.md` |
| `docs/security/SECURITY_ASSESSMENT_2027.md` | `docs/archive/previous-sets/security/SECURITY_ASSESSMENT_2027.md` |
| `ELEKEZA_AI_READINESS_REPORT.md` | `docs/archive/root-reports/ELEKEZA_AI_READINESS_REPORT.md` |
| `ELEKEZA_BROWSER_DEMO_REPORT.md` | `docs/archive/root-reports/ELEKEZA_BROWSER_DEMO_REPORT.md` |
| `ELEKEZA_COMPLETION_REPORT.md` | `docs/archive/root-reports/ELEKEZA_COMPLETION_REPORT.md` |
| `ELEKEZA_CURRENT_STATE_AUDIT.md` | `docs/archive/root-reports/ELEKEZA_CURRENT_STATE_AUDIT.md` |
| `ELEKEZA_DATA_INFRASTRUCTURE_AUDIT.md` | `docs/archive/root-reports/ELEKEZA_DATA_INFRASTRUCTURE_AUDIT.md` |
| `ELEKEZA_DOCUMENTATION_RECONCILIATION.md` | `docs/archive/root-reports/ELEKEZA_DOCUMENTATION_RECONCILIATION.md` |
| `ELEKEZA_EXTERNAL_INTEGRATIONS.md` | `docs/archive/root-reports/ELEKEZA_EXTERNAL_INTEGRATIONS.md` |
| `ELEKEZA_FINAL_DELIVERY_REPORT_2026-12-30.md` | `docs/archive/root-reports/ELEKEZA_FINAL_DELIVERY_REPORT_2026-12-30.md` |
| `ELEKEZA_FINAL_RELEASE_DECISION.md` | `docs/archive/root-reports/ELEKEZA_FINAL_RELEASE_DECISION.md` |
| `ELEKEZA_IMPORT_INTEGRITY_REPORT.md` | `docs/archive/root-reports/ELEKEZA_IMPORT_INTEGRITY_REPORT.md` |
| `ELEKEZA_INFRASTRUCTURE_VERIFICATION_REPORT.md` | `docs/archive/root-reports/ELEKEZA_INFRASTRUCTURE_VERIFICATION_REPORT.md` |
| `ELEKEZA_INSTITUTIONAL_DEMO_READINESS.md` | `docs/archive/root-reports/ELEKEZA_INSTITUTIONAL_DEMO_READINESS.md` |
| `ELEKEZA_INSTITUTIONAL_READINESS_MASTER_REPORT.md` | `docs/archive/root-reports/ELEKEZA_INSTITUTIONAL_READINESS_MASTER_REPORT.md` |
| `ELEKEZA_MASTER_PRODUCTION_READINESS.md` | `docs/archive/root-reports/ELEKEZA_MASTER_PRODUCTION_READINESS.md` |
| `ELEKEZA_OPERATIONS_RUNBOOK.md` | `docs/archive/root-reports/ELEKEZA_OPERATIONS_RUNBOOK.md` |
| `ELEKEZA_PHASE_IV_INDEPENDENT_RELEASE_AUDIT.md` | `docs/archive/root-reports/ELEKEZA_PHASE_IV_INDEPENDENT_RELEASE_AUDIT.md` |
| `ELEKEZA_PILOT_ACCEPTANCE_MATRIX.md` | `docs/archive/root-reports/ELEKEZA_PILOT_ACCEPTANCE_MATRIX.md` |
| `ELEKEZA_POSTGRESQL_VERIFICATION.md` | `docs/archive/root-reports/ELEKEZA_POSTGRESQL_VERIFICATION.md` |
| `ELEKEZA_RELEASE_CHECKLIST.md` | `docs/archive/root-reports/ELEKEZA_RELEASE_CHECKLIST.md` |
| `ELEKEZA_SECURITY_AND_CHILD_DATA_AUDIT.md` | `docs/archive/root-reports/ELEKEZA_SECURITY_AND_CHILD_DATA_AUDIT.md` |
| `ELEKEZA_SECURITY_AND_DEPENDENCY_REPORT.md` | `docs/archive/root-reports/ELEKEZA_SECURITY_AND_DEPENDENCY_REPORT.md` |
| `ELEKEZA_SPRINT2_MASTER_REPORT.md` | `docs/archive/root-reports/ELEKEZA_SPRINT2_MASTER_REPORT.md` |
| `ELEKEZA_SPRINT2_PRESERVATION_REPORT.md` | `docs/archive/root-reports/ELEKEZA_SPRINT2_PRESERVATION_REPORT.md` |
| `ELEKEZA_WORKFLOW_COMPLETENESS.md` | `docs/archive/root-reports/ELEKEZA_WORKFLOW_COMPLETENESS.md` |

## Appendix B — Intentionally retired files

None in this pass. Earlier consolidation commits had already removed superseded files before this pass (for example root `CHANGELOG.md`, `DECISIONS.md` and older duplicate docs); they remain in Git history. No file was deleted to make the tree look cleaner.

Evidence and asset notes left outside `docs/` on purpose:

| Path | Why it stays |
|---|---|
| `release-evidence/*.md`, `e2e-evidence/**/*.md`, `sprint2-evidence/**/*.md`, `artifacts/**/*.md` | Recorded evidence and audit artefacts written by scripts |
| `demo-data/README.md` | Instructions shipped with the synthetic CSV |
| `ai-elewa/prompts/COMORBID_RULES.md` | Runtime prompt asset |
| `frontend/AGENTS.md` | Generated tooling note |
