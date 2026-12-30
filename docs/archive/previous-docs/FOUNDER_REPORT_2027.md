# FOUNDER REPORT — ELEKEZA 2027 PROGRAMME

**To:** Harrison Muturi, AD Group / Afrika Digitalis
**From:** Buffy (engineering review)
**Date:** 2026-12-13
**Tree reviewed:** `6247791` on `consolidation/2026-11-19`, plus 297 uncommitted entries

> **Status, 2026-12-13 later pass:** PostgreSQL 16, the AI offline suite and the browser suite have
> now been executed, and the financial model has been re-derived. Read
> `docs/FOUNDER_DECISION_REPORT_2027.md` for the current position. The statements below that say
> "0 journeys run" and "no PG16 proof" are superseded.

---

## 1. What was broken?

| # | Broken | Severity |
|---|---|---|
| 1 | No reachable deployment. `staging.elekeza.app` refuses connections; `elekeza.app/api/health` returns 404 | P0 |
| 2 | Password reset creates a token but sends no email (no SMTP). A real user cannot recover an account | P1 |
| 3 | No per-learner erasure. Erasure is account-level and anonymises; a guardian cannot erase one learner’s records | P1 |
| 4 | No ODPC registration, DPIA or signed DPA | P1 (legal) |
| 5 | No live payments. M-Pesa is mock-only without Daraja credentials | P1 |
| 6 | No live AI. The provider key is missing, so the product’s main claim is unproven live | P1 |
| 7 | PostgreSQL 16 has never been exercised. Migrations are proven on 15.17 only | P1 |
| 8 | Documentation says two delivered features (messaging recipients, class creation) are still open | P2 |
| 9 | Redis is deployed but no code uses it; rate limits are per instance | P3 |
| 10 | `PORT` is ignored by the backend | P3 |

## 2. What was repaired?

**Nothing in the code was changed by this programme.** Two items that earlier audits listed as open
were verified as **already fixed** in the tree:

- **EL-NEW-02 messaging:** messages are saved against the recipient with the sender recorded, both
  inboxes exist, and tenancy is enforced both ways.
- **EL-F-007 class creation:** `POST /api/attendance/classes` exists with tenant scoping, duplicate
  detection, audit logging, and a working “New class” form in the UI.

This programme produced the audit, the defect register, the journey matrix, the security assessment,
the AI assessment, the deployment assessment, the test evidence, the blockers register, the
regulatory checklist, the business plan, the financial model, the revenue charts, the sales strategy,
the document pack and this report.

## 3. What was removed?

**Nothing.** Phase B cleanup was not executed because 297 uncommitted entries have no recorded owner,
and deleting or committing them is your decision. The plan is written, with a verification step for
every item, in `docs/engineering/CLEANUP_AND_PRESERVATION.md`.

Three deleted documents contain content not in the consolidated set and should be restored first:
`PAYMENT-EDGE-ALLOWLIST-OPERATIONS.md`, `PAYMENT-DARAJA-SANDBOX-VERIFICATION.md`,
`GOVERNANCE-DECISION-REGISTER.md`.

## 4. What was preserved?

All source, all 21 migrations, all tests, the release and E2E evidence, the 7 consolidated documents,
the `docs/audit/2026-12` reports, all branches and tags, and every uncommitted file — including the
untracked `README.md`.

## 5. What works end to end?

**Verified today:** the backend suite (433 tests, 0 failures, 0 skipped), frontend typecheck,
101 frontend tests, and the production build.

**Verified earlier and not contradicted by this pass:** login/refresh/logout, CSRF, CORS, role
separation, guardian revocation without re-login, AI fail-closed behaviour, migration from zero on
PostgreSQL 15, demo-seed gate in prod.

**Implemented but never run in a browser:** two-way messaging, class creation, CSV learner import,
attendance registers, timetables, quizzing, assignments, guardian reports, fee statements,
subscription state.

No journey is accepted end to end in this pass. That is the honest position.

## 6. What remains unverified?

- Every browser journey (42 defined, 0 run).
- PostgreSQL 16.
- AI positive path.
- Live M-Pesa, SMS, email, R2 storage.
- Any deployment.
- Accessibility conformance (no automated gate).
- Analytics data source (real vs demo).
- Cross-tenant behaviour under a real second school.

## 7. What requires external credentials?

| Need | Who supplies |
|---|---|
| `AI_API_KEY` (Groq or equivalent) | founder |
| `MPESA_*` and Daraja approval | founder + Safaricom |
| `AFRICA_TALKING_*` and sender ID | founder |
| `MAIL_*` (SMTP) | founder |
| `CLOUDFLARE_R2_*` | founder |
| Host, domain, DNS, TLS | founder |
| `SENTRY_DSN` | founder |
| Deploy authorisation in writing | founder |

## 8. What legal and regulatory work remains?

1. ODPC registration as controller/processor.
2. DPIA for children’s data.
3. Signed DPA template and a signed DPA per school.
4. Public privacy notice and guardian consent form.
5. Contributor copyright assignments and a `LICENSE` file.
6. KICD decision: host school content (no approval needed), or publish Elekeza content (curation
   required).
7. Trademark search and filing for “Elekeza”.
8. Vendor register with cross-border transfer disclosure.
9. Incident response process with a named owner.

## 9. What prevents the first paying school?

Four things, in order:

1. **A working URL with a real school seeded.** Without it there is no demo, no pilot, no sale.
2. **Account recovery.** A teacher who cannot reset a password is a support incident in week one.
3. **A signed DPA plus ODPC registration.** A school will not hand over children’s data without it.
4. **One case study with real numbers.** Interest is not proof; a paid pilot is.

Engineering can close 1 and 2 in about two days. 3 and 4 are calendar work.

## 10. What prevents scaling to 20 schools?

- Live fee collection (or a clear position that fees stay outside the product).
- Support capacity: one founder cannot serve 20 schools and sell.
- Monitoring: faults must be found before a principal calls.
- Backups and a rehearsed restore.
- Per-learner erasure, so privacy requests do not become a manual crisis.
- Shared rate limiting if more than one backend instance runs.

## 11. What is the expected operating cost?

Lean team: **KSh 190,000 per month, KSh 2.28 million per year** (founder draw, part-time engineer,
hosting, marketing, legal). This excludes a second engineer, an office and a salesperson.

## 12. What is the financial outlook?

| | Worst | Baseline | Best |
|---|---|---|---|
| Schools | 5 | 20 | 50 sold / 45 active |
| Year-one revenue | 164,000 | 1,500,000 | 6,026,000 |
| Exit MRR | 30,000 | 200,000 | 630,000 |
| ARR run rate | 360,000 | 2,400,000 | 7,560,000 |
| Net operating cash | −2,396,500 | −1,984,000 | +938,260 |
| Break-even schools | 39 | 22 | 15 |

**The central finding: price matters more than volume.** At KSh 6,000 the business needs 39 schools
just to cover fixed cost. At KSh 10,000 it needs 22. At KSh 14,000 it needs 15 and turns cash-positive
in month 9.

The baseline needs about **KSh 2.8 million** of funding for 2027. That is the number to plan around.

## 13. What decisions require founder approval?

1. **Deploy** to a pilot host, and authorise the tree to be committed first.
2. **Commit the documentation consolidation** (266 deletions, 7 docs, README) on a branch.
3. **Price:** hold all three tiers, or launch Growth only at KSh 10,000.
4. **Content model:** host only, or publish (KICD).
5. **Funding:** self-fund KSh 2.8 M, or raise.
6. **Android:** confirm deferral to 2028 in writing.
7. **Payments:** integrate M-Pesa in 2027, or keep fees outside the product.
8. **AI provider:** choose one primary and a monthly cap.

---

## The one-line truth

The code is stronger than the documents claim and weaker than a customer needs. The distance to
revenue is deployment, account recovery, legal paperwork and one paid pilot — not features.

**Classification earned today: DEMO-READY.** Pilot-ready requires a live host, SMTP, a signed DPA and
a PostgreSQL 16 proof.

## Where to read next

| Question | Document |
|---|---|
| What is in the repository? | `docs/engineering/REPOSITORY_AUDIT.md` |
| What is broken, feature by feature? | `docs/engineering/FEATURE_DEFECT_REGISTER.md` |
| What must be tested before a pilot? | `docs/engineering/JOURNEY_ACCEPTANCE_MATRIX.md` |
| What did the tests show? | `docs/engineering/TEST_EVIDENCE.md` |
| Is it secure? | `docs/security/SECURITY_ASSESSMENT_2027.md` |
| Can we deploy? | `docs/engineering/DEPLOYMENT_ASSESSMENT.md` |
| What blocks us? | `docs/engineering/BLOCKERS_REGISTER.md` |
| What do we need legally? | `docs/compliance/REGULATORY_AND_LICENSING_CHECKLIST.md` |
| What is the business? | `docs/commercial/BUSINESS_PLAN_2027.md` |
| What are the numbers? | `docs/commercial/financial-model.html` |
| How do we sell? | `docs/commercial/SCHOOL_SALES_STRATEGY_2027.md` |
| What documents do schools sign? | `docs/commercial/COMMERCIAL_DOCUMENT_PACK.md` |
