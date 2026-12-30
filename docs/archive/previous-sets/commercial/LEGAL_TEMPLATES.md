# LEGAL TEMPLATE PACK — CUSTOMER AGREEMENTS

> **TEMPLATES. Not legal advice. A Kenyan advocate must review every clause before use.**
> Replace every `[BRACKETED]` field. Do not send a template to a school without review.
> Version 1.0 · 2026-12-13 · AD Group / Afrika Digitalis

---

## 1. SCHOOL SERVICE AGREEMENT (summary form)

**Parties:** AD Group (trading as Elekeza) (“Supplier”) and `[SCHOOL LEGAL NAME]` (“School”).

**1. Term.** From `[START DATE]` for `[12]` months, renewable for successive 12-month terms unless
either party gives 60 days’ written notice before the renewal date.

**2. Service.** The Supplier provides access to the Elekeza web platform for the School’s learners,
guardians, teachers and administrators, on the plan in Schedule A. The Service is delivered over the
internet; the School provides devices, connectivity and staff.

**3. Fees.** `[KSH AMOUNT]` per month, payable `[monthly in advance / termly]` by `[M-Pesa Paybill /
bank transfer]`. Onboarding fee `[KSH AMOUNT]`, payable on signature. Fees exclude VAT if applicable.
Late payment beyond 30 days may suspend access after 7 days’ written notice.

**4. School responsibilities.**
(a) Obtain and keep verifiable guardian consent for each learner before uploading learner data.
(b) Upload only data the School is entitled to process.
(c) Keep administrator accounts secure and tell the Supplier of any suspected compromise.
(d) Do not use the Service to diagnose, label or exclude a learner.
(e) Appoint a champion who completes training.

**5. Supplier responsibilities.**
(a) Provide the Service with reasonable skill and care.
(b) Apply the security controls in the Security Policy.
(c) Process personal data only as described in the DPA.
(d) Give 30 days’ notice of material changes that reduce functionality.
(e) Provide support per the Support Policy.

**6. Data ownership.** The School owns its data. The Supplier owns the software, the platform and
anonymised, aggregated statistics. On termination the School may export its data for 60 days, after
which it is deleted per the Retention Policy.

**7. Availability.** Target 99.5% monthly uptime, excluding scheduled maintenance notified 48 hours in
advance. Service credits per the SLA.

**8. Limitation of liability.** Neither party excludes liability for death, personal injury, fraud, or
breach of data protection law caused by its own act. Otherwise the Supplier’s total liability in any
12-month period is limited to the fees paid in that period.

**9. Intellectual property.** The Supplier retains all rights in the platform. The School retains all
rights in its content. The School grants the Supplier a licence to host and process its content to
provide the Service.

**10. Confidentiality.** Each party protects the other’s confidential information for 3 years after
termination, except where disclosure is required by law.

**11. Termination.** Either party may terminate for material breach not cured within 30 days of
written notice, or on insolvency. On termination the Supplier provides an export and then deletes
data per the DPA.

**12. Governing law.** Laws of Kenya. Disputes go to negotiation, then mediation, then the courts of
Kenya.

**Schedule A — Plan and fees.** `[Plan, learners, modules, fee, onboarding]`
**Schedule B — DPA.** Attached.
**Schedule C — SLA and Support Policy.** Attached.

---

## 2. DATA PROCESSING AGREEMENT (DPA)

**Roles:** the School is the **data controller**; the Supplier is the **data processor**.

**1. Scope.** Processing of learner, guardian and staff personal data for the purpose of providing the
Elekeza service, for the term of the Service Agreement.

**2. Categories of data.** Name, admission number, class, attendance, assessment results, learning
profile and accessibility settings, guardian name and contact, staff name and contact, messages sent
in the platform. **No** biometric data, no health diagnosis, no location tracking, no payment card
data.

**3. Data subjects.** Learners (including children), guardians, teachers, school administrators.

**4. Processor obligations.**
(a) Process only on documented instructions.
(b) Ensure staff are bound by confidentiality.
(c) Implement the security measures in Annex 1.
(d) Assist with data subject requests within 5 working days.
(e) Notify the School of a personal data breach without undue delay and within 48 hours of
becoming aware, with the facts known at the time.
(f) Delete or return data at the end of the agreement.
(g) Allow one audit per year, or more after a breach, on 14 days’ notice.

**5. Sub-processors.** The School authorises the sub-processors in the Vendor Register (hosting,
database, email, SMS, AI provider, error tracking). The Supplier gives 30 days’ notice of a new
sub-processor and the School may object on reasonable data-protection grounds.

**6. International transfers.** Data may be processed outside Kenya by the listed sub-processors.
The Supplier ensures appropriate safeguards (standard contractual clauses or equivalent) and
discloses locations in the Vendor Register.

**7. Children’s data.** The School confirms it holds verifiable guardian consent for each learner.
The Supplier provides consent capture and withdrawal tools. AI features send lesson text and
learning-profile codes only; they do not send learner names, contacts or admission numbers.

**8. AI processing.** AI simplification and tutoring are automated. No automated decision with legal
effect is made about a learner. A teacher or guardian can request human review.

**Annex 1 — Security measures.** Encryption in transit (TLS 1.2+); hashed passwords; role-based
access; audit logging; tenant isolation; backups; access review; incident response; staff
confidentiality.

---

## 3. SERVICE LEVEL AGREEMENT (SLA)

| Item | Commitment |
|---|---|
| Availability | 99.5% per calendar month, measured on the API health endpoint |
| Planned maintenance | Outside 06:00–18:00 EAT on school days; 48 hours’ notice |
| P1 response | 2 working hours; workaround target 8 hours |
| P2 response | 1 working day |
| P3 response | 3 working days |
| Data durability | Daily backup; 7-day retention; restore target 4 hours |
| Support hours | 08:00–17:00 EAT, Monday–Friday, excluding public holidays |
| Status communication | Email or WhatsApp to the named champion |

**Service credits:** availability below 99.5% → 5% of monthly fee; below 98% → 15%; below 95% → 30%.
Credits are the sole remedy and must be claimed within 30 days.

**Exclusions:** school connectivity, school devices, third-party provider outages outside the
Supplier’s control, force majeure, misuse.

---

## 4. PILOT AGREEMENT (30 days)

**Purpose:** evaluate Elekeza with one class and its teachers and guardians.

**Scope:** `[N]` learners, `[N]` teachers, one class, one subject. Fee KSh 5,000, credited against
the first subscription if the School converts.

**Success measures (agreed before start):**
1. `[80]%` of pilot teachers record attendance at least twice a week.
2. `[70]%` of pilot learners open at least two lessons.
3. At least `[5]` guardians log in.
4. The principal confirms one administrative task is faster than before.

**Data:** the DPA applies from day one. The School may withdraw and request deletion at any time.

**End:** a written review within 5 working days. Neither party is obliged to continue.

---

## 5. ACCEPTABLE USE POLICY

Users must not:
- upload content that is unlawful, harmful, or infringes copyright;
- attempt to access another school’s data;
- share accounts or passwords;
- scrape, reverse engineer or resell the service;
- use the platform to diagnose, label or exclude a learner;
- upload malware or attempt to bypass security controls.

The Supplier may suspend an account that breaches this policy, with notice to the School, except
where immediate suspension is needed to protect learners or the platform.

---

## 6. PRICING SCHEDULE

| Plan | Monthly (KSh) | Annual prepay (KSh) | Learner limit | AI included |
|---|---|---|---|---|
| Essential | 5,000 | 50,000 | 150 | No |
| Growth | 10,000 | 100,000 | 400 | Yes |
| Institutional | 20,000 | 200,000 | Unlimited | Yes |
| Enterprise | Negotiated | Negotiated | Unlimited | Yes |

Onboarding: KSh 10,000 (remote) to KSh 20,000 (on-site). Training: included for two sessions; extra
sessions KSh 5,000 each. Data export: included. Custom report: quoted separately.

Prices are valid for 12 months from the signature date. Renewal prices may rise by up to 8% with 60
days’ notice.

---

## 7. SOFTWARE LICENCE (proprietary)

Copyright © 2026 AD Group / Afrika Digitalis. All rights reserved.

The Elekeza software is proprietary. No licence is granted except the right to use the hosted service
under a signed Service Agreement. Copying, modifying, distributing, sublicensing or reverse
engineering the software is prohibited except as permitted by law. Third-party components are used
under their own licences; see the Third-Party Licence Inventory.

**Repository status:** no `LICENSE` file exists today. Add this text as `LICENSE` before any
commercial signature.

---

## 8. THIRD-PARTY LICENCE INVENTORY (to complete)

| Component | Licence | Obligation |
|---|---|---|
| Spring Boot, Spring Security | Apache 2.0 | Attribution, NOTICE |
| Kotlin standard library | Apache 2.0 | Attribution |
| Flyway Community | Apache 2.0 | Attribution |
| PostgreSQL JDBC | BSD-2-Clause | Attribution |
| Next.js, React | MIT | Attribution |
| TanStack Query | MIT | Attribution |
| Axios | MIT | Attribution |
| Recharts | MIT | Attribution |
| FastAPI, uvicorn | MIT / BSD | Attribution |
| Groq, Anthropic, OpenAI SDKs | MIT / Apache 2.0 | Attribution |
| Langfuse SDK | MIT | Attribution |
| textstat | MIT | Attribution |
| pytesseract / Tesseract | Apache 2.0 / Apache 2.0 | Attribution; OCR binary licence |
| Lucide icons | ISC | Attribution |

**Action:** generate the exact list from lockfiles and confirm no GPL/AGPL component is linked into
the distributed frontend.
