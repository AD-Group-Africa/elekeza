# FOUNDER DECISION REPORT — FIRST PAYING SCHOOL

**To:** Harrison Muturi, AD Group / Afrika Digitalis
**From:** Buffy (validation sprint)
**Date:** 2026-12-13
**Tree:** `6247791` + 303 uncommitted entries. Nothing was committed, pushed or deployed.

---

## 1. The position after real testing

| Question | Answer | Evidence |
|---|---|---|
| Does it run on PostgreSQL 16? | **Yes** | 21/21 migrations, schema validation, 11 HTTP checks on 16.9 |
| Do the main screens work in a browser? | **Yes, for 52 tested paths** | 52/52 Playwright tests across five roles |
| Do the backend and frontend tests pass? | **Yes** | 433/0/0 and 101/101 |
| Are the numbers in the plan right? | **Yes** | Model reproduces every figure; one label corrected |
| Is it pilot-ready? | **No** | No host, no SMTP, no DPA, no backups |

**The product is demo-ready, not pilot-ready.** The remaining gap is operational, not functional.
Nothing in this sprint found a defect that stops a demo.

## 2. What the second pass changed in the record

| Item | First pass | Now |
|---|---|---|
| PostgreSQL 16 | Never run | **Proven**: 21/21, validate, seed gate, tenant isolation |
| Browser journeys | 0 of 42 | 13 pass, 12 partial, 17 not run |
| AI suite | Not run | 572 pass offline; 31 need a server and pass with one (603 total) |
| Class creation and messaging | Code only | Messaging proven in a browser round-trip; class creation proven on PG16 |
| Business plan | — | One label corrected; all figures confirmed |

## 3. Remaining requirements to onboard the first paying school

### 3.1 Must exist before the first demo (engineering, about 2 days)

| # | Requirement | Owner | Done when |
|---|---|---|---|
| 1 | A reachable host with TLS and PostgreSQL 16 | founder + engineering | `https://pilot.elekeza.app/api/health` returns `UP` |
| 2 | SMTP configured | founder | One password reset completes end to end |
| 3 | A seeded school with real class, learners and staff | engineering | Screens show the school's own data |
| 4 | Committed source and documentation | founder | `git status` is clean for source and docs |
| 5 | Backups plus one restore drill | engineering | Restored database accepts a login |

### 3.2 Must exist before the school hands over child data (calendar work)

| # | Requirement | Owner | Risk if late |
|---|---|---|---|
| 6 | Signed DPA and school agreement | founder + counsel | A cautious school will not start |
| 7 | ODPC registration as controller/processor | founder + counsel | Unlawful processing |
| 8 | DPIA for children's data | founder + counsel | Same |
| 9 | Public privacy notice and guardian consent form | founder | Signing delay |
| 10 | Named incident owner and contact list | founder | Ad-hoc breach handling |

Items 6–10 are drafted as templates in `docs/commercial/LEGAL_TEMPLATES.md` and
`docs/compliance/POLICIES.md`. They need review by a Kenyan lawyer, not more drafting.

### 3.3 Must exist before money changes hands

| # | Requirement | Owner | Note |
|---|---|---|---|
| 11 | A price the school accepts | founder | KSh 10,000/month is a hypothesis, not a fact |
| 12 | Either live M-Pesa or a clear "fees stay outside the product" position | founder | Daraja approval is external |
| 13 | Bank details, invoice template, receipt process | founder | Can be manual in year one |

## 4. Decisions that need you this week

| # | Decision | Recommendation | Cost of delay |
|---|---|---|---|
| 1 | **Deploy to a pilot host** | Yes. It closes the largest blocker | No demo, no pilot, no sale |
| 2 | **Commit the tree** | Yes, on a branch, after review. 4 source files and 303 entries exist in no commit | A clone cannot reproduce today's results |
| 3 | **Price for the first pilot** | Start with Growth at KSh 10,000 plus a KSh 15,000 onboarding fee | Every plan figure stays a guess |
| 4 | **Payment position for 2027** | Keep fees outside the product for the first school | Blocks onboarding on Safaricom |
| 5 | **AI provider** | One provider (Groq), hard monthly cap, AI as a Growth feature | The differentiator stays unproven live |
| 6 | **Content model** | Host school content only in 2027 | KICD curation delays launch |
| 7 | **Funding** | KSh 2.8 M baseline for 2027 | Cash crisis in Q2 |
| 8 | **Android** | Confirm deferral to 2028 in writing | Wasted engineering attention |

## 5. What to fix before the first school, in order

| Order | Item | Effort | Blocker ID |
|---|---|---|---|
| 1 | Host, DNS, TLS, PostgreSQL 16 | 1 day | B-01 |
| 2 | SMTP and a proven reset | 3 h | B-02 |
| 3 | Backups and a restore drill | 2 h | B-09 |
| 4 | Mark the 31 AI live tests | 2 h | B-21 |
| 5 | Commit the source changes | 1 h | B-23 |
| 6 | Test the 6 onboarding journeys (T4, A4, A6, A7, P5, P6) | 1–2 days | — |
| 7 | Sign the legal pack | external | B-04, B-05 |
| 8 | Per-learner erasure | 2–3 days | B-03 |

## 6. What will still be true after that

- Payments will be mock until Safaricom approves Daraja.
- AI will produce no output until a provider key exists.
- Analytics reconciliation and CSV import will still be untested.
- Two of every three journeys will still have no browser evidence for some scenario.
- The price will still be a hypothesis until a principal agrees to it.

## 7. The one-line truth

The product runs. The database is proven. The browser works. What is missing is a host, mail, a
signature and a price — none of which engineering can supply alone.

**Classification: DEMO-READY. Pilot-ready needs items 1–5 in §3.1 and items 6–10 in §3.2.**
