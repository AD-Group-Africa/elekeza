# ELEKEZA 2027 — BUSINESS PLAN

**Prepared for:** Harrison Muturi · AD Group / Afrika Digitalis
**Date:** 2026-12-13
**Status:** Plan. No customer, price, or revenue figure in this document has been validated by a sale.

---

## 1. Positioning

**Elekeza — Inclusive Learning & Education Infrastructure.**

Elekeza is not a school-management dashboard with a logo on it. Its reason to exist is that a learner
who struggles to read gets the same lesson, at the right level, with the right presentation, and a
guardian can see progress without waiting for a term report.

| We are | We are not |
|---|---|
| Infrastructure a school runs its learning on | A marketplace of content |
| Inclusive by design (readability, TTS, profiles) | A special-needs diagnosis tool |
| A web/PWA product for Kenyan schools | A native mobile app in 2027 |
| Sold to schools, used by four roles | Sold to individual learners |

**Primary customer:** a school that already pays for administration and wants better learner progress
visibility.
**Primary users:** learner, guardian, teacher, school administrator.
**Buyer:** principal, director or proprietor. **Champion:** academic head or ICT teacher.

## 2. What the product can honestly claim today

| Claim | Evidence |
|---|---|
| All four roles have working screens | 62 routes build; role rules in code |
| 433 backend tests pass | Run 2026-12-13 |
| 101 frontend tests pass | Run 2026-12-13 |
| Guardian access can be revoked instantly | 13/13 tests |
| AI output fails safely when the provider fails | Code + prior live probe |
| Class creation works | Implemented; no browser test |
| Two-way guardian–teacher messaging | Implemented; no browser test |

**Cannot claim:** live deployment, live payments, live AI, KICD approval, ODPC compliance, WCAG
conformance, customer numbers.

## 3. Market and segmentation

There is no verified count of Kenyan private schools in this repository. Do not quote one until a
source is filed. The plan uses a bottom-up sales target instead of a top-down market size.

**Qualification criteria for a 2027 prospect:**

| Criterion | Why |
|---|---|
| 150–800 learners | Enough fee revenue to pay KSh 10,000/month; small enough to onboard in a day |
| Already uses a computer for exams or reports | Baseline digital readiness |
| Has at least one learner with an identified learning difficulty | The product solves a felt problem |
| Principal is the decision maker, or can approve in one meeting | Short sales cycle |
| Fee collection is functional | They can pay |
| Within 2 hours of Nairobi or reachable online | Implementation cost |

**Segments, in order of fit:**

1. **Inclusive/ remedial units inside mainstream private schools** — strongest fit.
2. **Small private academies** (200–500 learners) — fast decision, price sensitive.
3. **NGO-run or faith-based schools with donor funding** — sponsored deployment.
4. **Public schools** — not a 2027 target: procurement cycle too long, connectivity uncertain.

## 4. Pricing

| Plan | Monthly (KSh) | Included | Target buyer |
|---|---|---|---|
| Essential | 5,000 | Up to 150 learners, attendance, lessons, quizzes, guardian view | Small academy |
| Growth | 10,000 | Up to 400 learners, AI simplification, reports, messaging | Mainstream private school |
| Institutional | 20,000 | Unlimited learners, multi-campus, priority support, data export | Group of schools |
| Enterprise | Negotiated | DPA, SLA, on-boarding, training, custom integration | NGO / chain |

**One-off:** onboarding KSh 10,000–20,000 (data import, staff training, first-week support).
**Annual prepay:** 10 months for 12 (a 17% discount) to improve cash flow.

**These are hypotheses.** Validation method: ask five principals what they pay today for their
current system, then offer a 30-day paid pilot at the proposed price. A pilot that is free proves
interest, not willingness to pay.

## 5. Three scenarios (modelled)

Full editable model: `docs/commercial/financial-model.html`.
Assumptions: first sale in month 2 (baseline) / 5 (worst) / 1 (best); churn 2% / 4% / 1.5% monthly;
collection 92% / 85% / 96%; fixed cost KSh 190,000/month; onboarding cost KSh 12,000 per school; CAC
KSh 35,000 / 35,000 / 30,000; AI KSh 300–500 and support KSh 800 per school per month.

| Metric | Worst | Baseline | Best |
|---|---|---|---|
| Schools sold in 2027 | 5 | 20 | 50 |
| Active at year end (after churn) | 5 | 20 | 45 |
| Average monthly fee | 6,000 | 10,000 | 14,000 |
| Onboarding fee | 10,000 | 15,000 | 20,000 |
| Q1 revenue | 0 | 120,000 | 830,000 |
| Q2 revenue | 16,000 | 285,000 | 1,400,000 |
| Q3 revenue | 56,000 | 480,000 | 1,802,000 |
| Q4 revenue | 92,000 | 615,000 | 1,994,000 |
| **Year-one revenue** | **164,000** | **1,500,000** | **6,026,000** |
| Exit MRR | 30,000 | 200,000 | 630,000 |
| ARR run rate | 360,000 | 2,400,000 | 7,560,000 |
| Cash collected | 139,400 | 1,380,000 | 5,784,960 |
| Service cost | 80,900 | 384,000 | 1,066,700 |
| Acquisition cost | 175,000 | 700,000 | 1,500,000 |
| Fixed cost | 2,280,000 | 2,280,000 | 2,280,000 |
| **Net operating cash** | **−2,396,500** | **−1,984,000** | **+938,260** |
| Gross margin | 50.7% | 74.4% | 82.3% |
| Break-even schools (lean opex) | 39 | 22 | 15 |
| CAC payback | 7.1 months | 4.0 months | 2.4 months |
| Working capital need | 606,000 | 810,000 | 1,326,000 |

**Reading the table:**
- At KSh 6,000 average, the business does not work. 39 schools are needed just to cover fixed cost.
- At KSh 10,000, 22 schools cover fixed cost. The baseline target of 20 is one or two schools short.
- At KSh 14,000, the best case turns cash-positive in month 9.
- **Price is the largest single lever, not school count.**

## 6. Unit economics

| Item | Value | Note |
|---|---|---|
| Revenue per school per month | 10,000 | Baseline ARPU, subscription only |
| Service cost per school | 1,200 | AI 400 + support 800 |
| Contribution per school | 8,800 | Revenue minus service cost; before CAC and fixed cost |
| CAC | 35,000 | Modelled: 20 sales hours + demo costs |
| CAC payback | 4.0 months | |
| Average life at 2% churn | 50 months | |
| LTV (contribution 8,800 × 50 months) | 440,000 | Undiscounted; gross profit, not revenue |
| LTV : CAC | 12.6 : 1 | Attractive **if** churn stays at 2% |
| Year-one cost per onboarded school | 54,200 | Includes CAC and implementation |

**Watch:** year-one cost per school exceeds the annual subscription. A school must stay about
7 months before it repays acquisition and onboarding. Churn above 10% a year breaks the model.

## 7. Operating cost (lean team)

| Line | Monthly (KSh) | Annual (KSh) |
|---|---|---|
| Founder draw | 90,000 | 1,080,000 |
| Part-time engineer | 60,000 | 720,000 |
| Hosting, database, email, SMS credits | 12,000 | 144,000 |
| Marketing and school visits | 20,000 | 240,000 |
| Legal, accounting, compliance | 8,000 | 96,000 |
| **Total** | **190,000** | **2,280,000** |

Not included: a second engineer (KSh 150,000/month), an office, or a salesperson. At 50 schools, add
support capacity: the model’s best case assumes fixed cost stays at 190,000, which is optimistic.

## 8. Break-even

| Scenario | Schools needed | When |
|---|---|---|
| Worst (KSh 6,000) | 39 | Not in 2027 |
| Baseline (KSh 10,000) | 22 | Q1 2028 |
| Best (KSh 14,000) | 15 | Already passed in Q3 2027 |

Cash break-even needs the schools **and** the collection rate. At 85% collection, the worst case
never recovers.

## 9. Funding need

| Scenario | Year-one cash gap | Working capital | Total |
|---|---|---|---|
| Worst | 2,396,500 | 606,000 | **≈ 3.0 M** |
| Baseline | 1,984,000 | 810,000 | **≈ 2.8 M** |
| Best | — (positive) | 1,326,000 | **≈ 1.3 M buffer** |

The baseline needs about KSh 2.8 million to run 2027 without a cash crisis. That is the number to
raise, lend against, or fund from other AD Group revenue.

## 10. Quarterly operating plan

| Quarter | Commercial focus | Product focus | Target |
|---|---|---|---|
| Q1 | 10 discovery meetings; 2 paid pilots | Deploy pilot host; SMTP; PG16; DPA | 2 paying schools |
| Q2 | First 5 case studies; referral offer | Per-learner erasure; monitoring | 5 schools |
| Q3 | Referral programme; NGO conversations | Live M-Pesa; support process | 12 schools |
| Q4 | Renewals; Institutional plan | Reporting; onboarding automation | 20 schools |

## 11. Risks

| Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|
| Schools will not pay KSh 10,000 | Medium | High | Test price in the first 5 conversations; offer a smaller Essential tier |
| Churn above 20% a year | Medium | High | Onboarding quality; weekly usage review; teacher champion |
| AI cost per school exceeds KSh 400 | Medium | Medium | Cache simplifications; cap tokens; make AI a Growth feature |
| Guardian smartphone access is low | High | Medium | SMS summaries; teacher-printed reports |
| Safaricom approval delays | Medium | Medium | Offer bank transfer in year one; payments are not the core value |
| Legal/compliance delay | High | High | Start ODPC and DPA work in January |
| Founder is the only salesperson | High | Medium | Hire commission-only agent after 10 schools |
| Security incident with child data | Low | Very high | Backups, access control, incident policy, insurance |

## 12. Decisions the founder must make

1. Price: hold the three tiers, or start at one Growth price?
2. Content: host school content only (lower legal risk), or publish Elekeza content (KICD process)?
3. Funding: self-fund KSh 2.8 M, or raise?
4. Sales: founder-led for all 20, or commission agent after 10?
5. AI: include in Growth, or sell as an add-on?
6. Android: confirm deferral to 2028 in writing.
