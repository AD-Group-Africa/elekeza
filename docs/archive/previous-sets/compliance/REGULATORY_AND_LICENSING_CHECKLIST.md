# REGULATORY AND LICENSING CHECKLIST (KENYA)

**Date:** 2026-12-13
**Prepared for:** AD Group / Afrika Digitalis — Elekeza
**Important:** this is a preparation checklist, not legal advice. A Kenyan advocate must confirm every
item before a school signs.

## 1. The four separate approvals — do not conflate them

| Track | What it authorises | Body | Does Elekeza need it now? |
|---|---|---|---|
| **Business registration** | The company may trade | Registrar of Companies (BRS) | Yes — confirm AD Group's registration and add Elekeza as a product/trading name |
| **Software licence** | The right to use the code | Owner (AD Group) | Yes — the repository has **no `LICENSE` file** |
| **Curriculum content approval** | Lesson content fits the Kenyan curriculum | KICD | Yes, **if** Elekeza supplies or publishes lesson content. Not needed for a pure tool that only hosts a school's own material |
| **Data protection registration** | Lawful processing of personal data | ODPC | Yes — the platform processes children's data |
| **Communications providers** | Sending SMS and taking mobile money | Safaricom (Daraja), Africa's Talking | Yes, for SMS and M-Pesa |

## 2. KICD — curriculum and content

**Legal basis:** KICD Act 2013, s.4(b): the Institute evaluates, vets and approves curriculum and
curriculum support materials for use in Kenya.
(https://new.kenyalaw.org/akn/ke/act/2013/4/eng@2022-12-31)

KICD publishes separate standards for each material type:

| Material type | KICD document | Key requirement |
|---|---|---|
| Educational mobile applications | *Standards for Educational Mobile Applications* (kicd.ac.ke) | Submit finished product; continuous submission; evaluation by level (ECDE, primary, secondary, tertiary); conditional pass requires resubmission; approved apps are published on the approved list |
| Online supplementary curriculum support materials | *Standards for Curation of Online Supplementary Curriculum Support Materials* | Finished products only; one submission per level; must not claim prior MoE/KICD approval |
| Digital course materials (CBC) | *Standards for Competence Based Digital Course Materials* | Submit finished product; operational manual for electronic aids |
| OER / user-generated content | *Standards for OERs and Guidelines for UGC* | Submit a developer profile form before upload |

**Fees:** KICD states that each submission must carry a non-refundable evaluation fee per material
proposal; the amount is given in the current submission document, not published as a fixed price.
(https://kicd.ac.ke/wp-content/uploads/2026/09/COMPLEMENTARY-MATERIALS-SUBMISSION-DOCUMENT-SEPTEMBER-2026.pdf)

**Practical reading for Elekeza:**
- The **software** (dashboards, attendance, fees, messaging) is not curriculum material and does not
  need KICD approval.
- The **AI-simplified lessons** and any Elekeza-authored quizzes are curriculum support material. If
  Elekeza sells them, they need curation.
- If a school uploads its own KICD-approved textbooks, Elekeza is a **host**, not a publisher. This
  is the lower-risk commercial model for 2027.
- Do not print “KICD approved” anywhere until an approval letter exists.

**Checklist:**
- [ ] Decide: does Elekeza publish content, or only host school content?
- [ ] If publishing: download the current submission document and standards for the relevant level.
- [ ] Register as a publisher or confirm legal representation in Kenya (KICD invites registered
      publishers).
- [ ] Prepare a finished product per level, with an operational manual.
- [ ] Pay the evaluation fee per proposal.
- [ ] Submit and track the curation stages.
- [ ] Keep the approval letter in the commercial pack.

## 3. Data protection — ODPC

| Item | Requirement | State |
|---|---|---|
| Registration as data controller/processor | Required for entities processing personal data | **Not done** |
| DPIA | Required for high-risk processing, which includes children's data at scale | **Not written** |
| Lawful basis | Consent or legitimate interest; for children, verifiable guardian consent | Consent table exists (`V21`); verification path needs review |
| Privacy notice | Plain-language notice to guardians | Needed; template in commercial pack |
| Data subject rights | Access, correction, erasure, portability | Erasure is account-level; per-learner missing |
| Retention schedule | Defined periods per data class | Policy needed |
| Breach notification | 72 hours to ODPC | Process needed |
| Processor contracts | DPAs with Render, Netlify, Groq, Safaricom, Africa's Talking, Cloudflare | None signed |
| Cross-border transfer | Provider locations must be disclosed | Needed |

Applicable law: Data Protection Act 2019; Children Act 2022. Legal review required.

## 4. Company and IP

| Item | State | Action |
|---|---|---|
| Company registration certificate | Not in repository | Confirm and file a copy |
| KRA PIN and tax compliance | Not in repository | Confirm |
| Trading name “Elekeza” | Not verified | Search the business names registry |
| Trademark for “Elekeza” | Not verified | Consider filing in class 9 and 41 |
| Copyright assignment from contributors | Not in repository | Get written assignment from every contributor (455 commits, 5 authors) |
| Repository `LICENSE` | **Absent** | Add a proprietary licence |
| Third-party licence inventory | **Absent** | Add; check Spring Boot (Apache 2.0), Next.js (MIT), FastAPI (MIT), provider SDKs |
| Contractor agreements | Not in repository | Confirm |

**Why this matters commercially:** a school contract usually warrants that the supplier owns or has
the right to license the software, and that it does not infringe third-party rights. Without a
licence file and contributor assignments, that warranty cannot be given honestly.

## 5. Payments and communications

| Provider | Requirement | State |
|---|---|---|
| Safaricom Daraja (M-Pesa) | Paybill/Till, app credentials, callback URL on public HTTPS, IP allowlist | No credentials |
| Africa's Talking | Account, API key, approved sender ID | No credentials |
| SMTP provider | Verified sending domain, SPF/DKIM | Not configured |
| Cloudflare R2 | Bucket, keys, CORS | Not configured |

## 6. Compliance calendar for 2027

| Month | Item |
|---|---|
| Jan | Company documents, licence, contributor assignments |
| Jan | ODPC registration filed; DPIA drafted |
| Feb | Privacy notice and guardian consent finalised; legal review |
| Feb | Decide content model (host vs publish); start KICD if publishing |
| Mar | DPA and school agreement signed template ready |
| Mar | Vendor register and cross-border disclosure |
| Apr | First school DPA signed before any real data |
| Jun | KICD submission (if publishing) aligned to the submission window |
| Sep | Annual data protection review |
| Dec | Licence and vendor register review |

## 7. Claims to avoid until evidence exists

- “KICD approved”
- “ODPC compliant”
- “GDPR compliant”
- “ISO 27001”
- “WCAG 2.1 AA certified”
- “Live M-Pesa payments”
- “Used by N schools” when N is a target rather than a fact
