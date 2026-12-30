# ELEKEZA — INSTITUTIONAL READINESS MASTER REPORT

**Prepared for:** Harrison Muturi, Founder & CEO, AD Group / Afrika Digitalis
**Date:** 14 December 2026
**Branch audited:** `consolidation/2026-11-19`, HEAD `6247791`, working tree with 304 uncommitted changes
**Companion reports:** `ELEKEZA_CURRENT_STATE_AUDIT.md`, `ELEKEZA_DATA_INFRASTRUCTURE_AUDIT.md`,
`ELEKEZA_AI_READINESS_REPORT.md`, `ELEKEZA_WORKFLOW_COMPLETENESS.md`,
`ELEKEZA_SECURITY_AND_CHILD_DATA_AUDIT.md`, `ELEKEZA_INSTITUTIONAL_DEMO_READINESS.md`

---

## 1. Executive summary

Elekeza is a real, working platform, not a prototype. The backend passes **433 automated tests**,
the frontend typechecks, passes **101 unit tests** and produces a production build, and the AI
service starts, fails closed and passes **603 tests**. I started the application and exercised
**45 live checks** across learner, teacher, guardian, school administrator and platform
administrator. Forty-four passed. The one failure is a documentation claim, not a broken feature.

It is **not** ready to be presented as pilot-ready, and not ready for real child data. Four reasons
stand above the rest:

1. **The repository is untraceable.** 304 changes are uncommitted, 266 tracked files are deleted in
   the working tree, and `README.md` does not exist in HEAD. What runs on this machine is not what
   is committed. Nothing may be released from this state.
2. **The claimed 28-CSV dataset does not exist.** There are zero CSV files in the repository. The
   "5,787 learners / 869 teachers" figure is unsupported and must be withdrawn or the corpus
   supplied.
3. **Key capabilities are missing or externals are absent.** Individualised learning plans do not
   exist. There is no data export. Account recovery, SMS, email, payments and cloud storage depend
   on credentials that are not configured. The live AI path has never been demonstrated.
4. **Child-data lifecycle is incomplete.** Account erasure anonymises; there is no per-learner
   deletion, no export, and no legal review. Audit logging is best-effort.

Against the mission's completion criteria, the reports exist, the actual state is established, and
findings are traceable. The remaining criteria are owner decisions and external configuration.

| Readiness dimension | Rating | Basis |
|---|---|---|
| Code correctness and test health | **Strong** | 433 backend, 101 frontend, 603 AI tests pass |
| Core learner / guardian / school workflows | **Good** | 25/25 live journey probes passed |
| Demonstration readiness (API level) | **Good** | 44/45 live checks; browser rehearsal still needed |
| Data infrastructure | **Weak** | Corpus absent; grade and guardian phone dropped; no export |
| AI capability | **Conditional** | Honest and safe; live model path blocked, TTS untested |
| Security posture | **Reasonable, incomplete** | Access control is strong; lifecycle and operations lag |
| Release traceability | **Broken** | Uncommitted tree, README not in HEAD |
| Institutional / legal readiness | **Not assessed** | No legal review; do not claim compliance |

**Verdict: safe to demonstrate privately with synthetic data after a browser rehearsal. Not safe
for a real school cohort yet.**

---

## 2. Actual repository state

| Item | State |
|---|---|
| Branch / HEAD | `consolidation/2026-11-19` / `6247791`; 8 commits ahead of origin |
| Working tree | 266 deletions, 9 modifications, 9 staged additions, 20 untracked files |
| `README.md` | On disk, **not in HEAD** |
| Backend | 46 controllers, 190 mappings, 66 test classes, Flyway V1–V21 |
| Frontend | 62 pages, 63 build route entries, PWA, Capacitor shell |
| AI | FastAPI, 4 routers, 4 providers, 21 test modules |
| Database | 61 tables across 21 migrations; H2 for tests; PostgreSQL not re-verified here |
| Dependencies | Backend pinned (PostgreSQL 42.7.14, Flyway 11.20.3); frontend Next 16 / React 19 |
| Secrets | No live secrets found; only `.env.example` placeholders |

The uncommitted state is the single most urgent operational risk. A reset, a clean checkout or a
fresh clone would produce a different repository, and the current documentation would be lost.

---

## 3. Verified completed functionality

These were executed and observed, not inferred:

- Backend suite **433/433**; frontend `tsc` clean, **101/101** unit tests, production build exit 0.
- AI service boot, `/health` 200, **603/603** tests, fail-closed 401 without the internal key, and an
  honest 422 when the provider key is invalid.
- Dev boot health 200 and live logins for learner, teacher, guardian, school administrator and
  platform administrator.
- Live authorization denials across roles (403) and anonymous access (401).
- Live CSV learner import: **10 created, 0 failed**, with one-time credentials returned.
- Live school registration (201) and first administrator login (200).
- Live staff creation (201) with a one-time temporary password.
- Live reads for lessons, quiz start, exams, assignments, progress, attendance, analytics, guardian
  wards/digest/reports/schedule, audit log and privacy policy/consent.
- Guardian revocation is immediate and covered by **13/13** dedicated tests.
- Payments callback integrity, quiz scoring and tenant isolation are covered by passing tests.

Full trail: `ELEKEZA_CURRENT_STATE_AUDIT.md` §4 and `ELEKEZA_WORKFLOW_COMPLETENESS.md` §2.

---

## 4. Outstanding engineering tasks

| Priority | ID | Task | State |
|---|---|---|---|
| P0 | REL-01 | Freeze and back up the working tree, then commit the consolidation deliberately | VERIFIED BROKEN |
| P0 | REL-02 | Make `README.md` and the maintained docs tracked | VERIFIED BROKEN |
| P1 | DATA-01 | Withdraw or supply the 28-CSV corpus | VERIFIED BROKEN (claim) |
| P1 | DATA-02 | Persist `grade` on import (or remove the column) | VERIFIED INCOMPLETE |
| P1 | DATA-03 | Persist `guardianPhone` on import | VERIFIED INCOMPLETE |
| P1 | SEC-01 | Configure SMTP and test real password reset | BLOCKED |
| P1 | SEC-02 | Decide and implement per-learner deletion | NOT IMPLEMENTED |
| P1 | FEAT-01 | Individualised learning plans | NOT IMPLEMENTED |
| P1 | DATA-04 | CSV/PDF export for roster, attendance, results, finance | NOT IMPLEMENTED |
| P2 | DB-01 | Fresh PostgreSQL 16 migration + `validate` gate | NOT TESTED |
| P2 | TEST-01 | Mark or convert the 31 server-dependent AI tests | VERIFIED INCOMPLETE |
| P2 | SEC-03 | Shared-store rate limiting; limit password reset | VERIFIED INCOMPLETE |
| P2 | SEC-04 | Centralised security-event logging and alerting | VERIFIED INCOMPLETE |
| P2 | DOC-01 | Correct four stale documentation claims (CS-07/08/09/10) | VERIFIED BROKEN (docs) |
| P2 | AI-01 | Validate the configured model identifier; obtain a real key | BLOCKED |
| P3 | DATA-05 | Enforce the 2 MB import cap and make import transactional | VERIFIED INCOMPLETE |
| P3 | OPS-01 | Honour the `PORT` variable | VERIFIED INCOMPLETE |
| P3 | AI-02 | Provider-backed Kiswahili translation | VERIFIED INCOMPLETE |
| P3 | TEST-02 | Playwright E2E and automated accessibility gate | NOT TESTED |

---

## 5. Security and privacy risks

**No path was found that lets a learner, guardian or teacher read another tenant's data.** The
access-control design is the strongest part of the system, and the revocation tests are excellent.

Highest risks:

| Severity | Risk | State |
|---|---|---|
| High | Repository untraceable; audited code is not committed code | VERIFIED BROKEN |
| High | Password reset inert without SMTP; real users cannot recover accounts | BLOCKED |
| High | No per-learner deletion; erasure anonymises only | NOT IMPLEMENTED |
| Medium | No data export; weak portability | NOT IMPLEMENTED |
| Medium | Audit trail is asynchronous and failure-tolerant; no central security log | VERIFIED INCOMPLETE |
| Medium | In-process rate limiting; no limiter on password reset | VERIFIED INCOMPLETE |
| Medium | CSP is `frame-ancestors` only | VERIFIED INCOMPLETE |
| Low | Committed demo credentials, gated to dev/test | VERIFIED WORKING with residual risk |

**Do not claim legal compliance.** A qualified review of consent wording, retention and erasure is
required before real child data. No real child data was used in this audit.

---

## 6. AI readiness

| Capability | State |
|---|---|
| FastAPI startup and health | VERIFIED WORKING |
| Internal-key auth fails closed | VERIFIED WORKING |
| Honest failure, no fabricated content | VERIFIED WORKING |
| Deterministic adaptation engine | VERIFIED WORKING (tests) |
| Tutor deterministic engine and honest provider flag | VERIFIED WORKING |
| Real model connectivity | BLOCKED BY EXTERNAL DEPENDENCY |
| Live simplified lesson, quiz or tutor answer | NOT TESTED |
| Text-to-speech | NOT TESTED (browser) |
| Kiswahili | VERIFIED INCOMPLETE (≈50-word offline dictionary) |
| Prompt-injection resistance | NOT TESTED |

The AI layer behaves honestly under failure. That is the right foundation. It has not yet produced
a single lesson from a real model in this environment.

---

## 7. Dataset readiness

- **0 of the expected 28 CSV files exist.** Not tracked, ignored or untracked. The claim is
  unsupported.
- One working import pipeline exists: 8 columns, learner plus guardian account creation, one-time
  credentials, verified 10/10 live.
- Two columns are silently lost: `grade` and `guardianPhone`.
- Invalid SNE values silently become `NONE`; the 2 MB cap is declared but not enforced.
- No export, no data-quality report, no dataset provenance.
- A clearly labelled synthetic cohort (`demo-data/`) was created and imported for demonstrations.

---

## 8. Institutional demonstration readiness

The demonstration works at API level: 44 of 45 live checks passed, including logins, role reads,
denials, import and school registration. The walkthrough in
`ELEKEZA_INSTITUTIONAL_DEMO_READINESS.md` is ready to rehearse.

It has **not** been viewed in a browser. Do not present it as "verified visually" until someone
clicks through it once on the demonstration machine.

Must be stated openly during any demonstration:

- No individualised learning plans.
- No export.
- AI is deterministic in this environment.
- TTS untested; Kiswahili partial.
- SMS, email, payments and storage are mocks.
- The data is fictional.
- The build is uncommitted.

---

## 9. Recommended pilot prerequisites

**Blocking, in order**

1. Commit and tag a reproducible release from a clean, backed-up working tree.
2. Withdraw or supply the dataset claim.
3. Run the PostgreSQL 16 migration and validate gate.
4. Configure SMTP and prove one real password reset.
5. Obtain a privacy/legal review and decide the per-learner deletion policy.
6. Fix the two silent data losses on import.
7. Rehearse the browser demonstration and run the Playwright suite once.

**Before the first real cohort**

8. Provide data export.
9. Shared-store rate limiting and security-event logging.
10. Off-site backups with a successful restore drill.
11. Real AI key, model validation and one end-to-end live lesson.
12. Written pilot agreement, licensed content, device plan.
13. Accessibility validation with real assistive-technology users — do not claim WCAG conformance
    before this.

---

## 10. Prioritised 14-day engineering execution plan

Assumes one engineer and founder approval at the marked gates. Days are ordered by risk reduction,
not by feature appeal.

### Days 1–2 — Release integrity (do this first)

- Back up the working tree outside Git.
- Review the 266 deletions against the new documentation set.
- Stage deliberately and commit the consolidation; tag `v0.2.1-audit-baseline`.
- Confirm a fresh clone builds and that `README.md` is tracked.
- **Gate: founder approval to commit. No push.**

### Days 3–4 — Verification gates

- Start PostgreSQL 16, boot the prod-profile JAR against an empty database, confirm 21 migrations,
  Hibernate `validate` and `users = 0`.
- Run the Playwright suite once and record the result honestly.
- Fix the 31 unmarked AI tests (mark them or convert to `TestClient`).
- Correct the four stale documentation claims in one commit.

### Days 5–6 — Data integrity

- Persist `grade`; persist `guardianPhone`.
- Make invalid `sneType` a row error.
- Enforce the 2 MB import cap; make import transactional or report partial writes explicitly.
- Add import tests for each case.
- **Gate: founder decision on whether to withdraw the 28-CSV claim.**

### Days 7–8 — Account recovery and operations

- Configure SMTP; send and consume a real reset token.
- Add a rate limiter to forgot-password.
- Add structured security-event logging for failed logins, denials and integration failures.
- Document the operator runbook for these.

### Days 9–10 — Data portability

- Add CSV export for roster, attendance, quiz/exam results and finance.
- Add the export buttons to the relevant administrator screens.
- Add tests for tenancy on every export.

### Days 11–12 — AI live proof

- Obtain a provider key; validate the model identifier.
- Run `pytest -m live` and `-m live_full`.
- Demonstrate one simplify call and one tutor answer end to end through the backend.
- Record cost and latency for one lesson.

### Days 13–14 — Demonstration and pilot pack

- Rehearse the browser walkthrough; fix any visual or navigation defect found.
- Re-run all suites and the two audit scripts; record the results.
- Assemble the pilot pack: accounts, synthetic data, known limitations, agreement checklist.
- **Gate: founder sign-off on pilot scope.**

### Explicitly out of scope for 14 days

Individualised learning plans, native mobile, USSD, multi-instance scaling, full CSP, formal
WCAG 2.2 audit, government or therapist portals.

---

## 11. What I changed, and how it was checked

No product code, configuration, dependency or existing document was modified. Nothing was
committed, pushed, deployed, reset or cleaned.

| Added file | Purpose | Check |
|---|---|---|
| `demo-data/synthetic-learners.csv` | Fictional cohort for the import demo | Imported live: 10/10 created |
| `demo-data/README.md` | Labels all records as fictional | Reviewed |
| `scripts/audit-2026-12-smoke.sh` | Reproducible demo and role smoke test | Run: 19 pass, 1 fail (documented) |
| `scripts/audit-2026-12-journeys.sh` | Reproducible journey probes | Run: 25 pass, 0 fail |
| Seven `ELEKEZA_*.md` reports | Required deliverables | Written from observed results |

The only failing live check is the README's `superadmin@elekeza.app` account, which the dev profile
does not create. That is a documentation defect; the account was not invented to hide it.

---

## 12. Final statement

Elekeza has earned more credit than its documentation gives it: class creation, messaging and
guardian revocation are all further along than the maintained docs claim. It also has less evidence
behind its headline numbers than an institution will assume: the dataset is absent, the AI has not
run against a real model, and the release is not committed.

The correct next move is not more features. It is to make the release reproducible, close the
account-recovery and data-lifecycle gaps, and prove the AI path once with a real key. After that,
a controlled pilot conversation is credible.

**Do not describe Elekeza as pilot-ready or production-ready on the basis of passing tests alone.**
