# COMPLIANCE POLICY PACK

> Drafts for legal review. Version 1.0 · 2026-12-13 · AD Group / Afrika Digitalis.
> Not legal advice. A Kenyan advocate and a data protection specialist must review before use.

---

## 1. PRIVACY NOTICE (guardian-facing, plain language)

**Who we are.** Elekeza is a learning platform operated by AD Group (“we”). Our contact:
`[EMAIL]`, `[PHONE]`, `[ADDRESS]`.

**Why we hold your child’s data.** Your child’s school uses Elekeza to record attendance, set
lessons, mark work and show you progress. We process the data on the school’s instructions. The
school decides what is collected; we keep it safe.

**What we hold.** Name, admission number, class, attendance, lesson activity, quiz and exam results,
learning preferences (for example larger text or read-aloud), your name and phone number, and
messages you send to a teacher.

**What we do not hold.** We do not collect health diagnoses, biometric data, location, or payment
card details. We do not sell data. We do not use your child’s data for advertising.

**Who sees it.** Your child’s teachers and school administrators. You see your own child’s records.
We do not show one family another family’s data, and we do not show one school another school’s data.

**AI.** Some lessons can be simplified by an AI service. It receives lesson text and a learning-level
code, not your child’s name or contact details. A teacher can review the result.

**How long we keep it.** While your child is at the school, plus the period the school’s retention
policy requires, then deleted or anonymised.

**Your rights.** Ask to see, correct, export or delete your child’s data, or withdraw consent.
Contact the school first; we act on the school’s instruction within 5 working days. You may complain
to the Office of the Data Protection Commissioner.

**Security.** Encrypted in transit, hashed passwords, role-based access, audit logs, backups.
No system is perfectly secure; we tell the school and the Commissioner about a breach as the law
requires.

---

## 2. GUARDIAN CONSENT FORM

I, `[GUARDIAN NAME]`, confirm that:
- I am the parent or legal guardian of `[LEARNER NAME]`, admission `[NUMBER]`.
- I have read the privacy notice, or it was read to me in `[English / Kiswahili]`.
- I consent to the school using Elekeza to process my child’s learning data as described.
- I consent to photographs or work samples being used in the school’s reports `[yes/no]`.
- I understand I can withdraw consent at any time, and that withdrawal may limit some features.

Signature / thumbprint: ________  Date: ________
Recorded by (staff name): ________  Method: `[paper / in-app]`

**Verification requirement:** for a child, consent must be given by a person with parental
responsibility. The school must record how identity was checked. The current platform records
consent but does not yet verify the guardian’s identity to a documented standard. **Open item B-03.**

---

## 3. DATA PROTECTION IMPACT ASSESSMENT (outline)

| Section | Content |
|---|---|
| 1. Description | Platform processes children’s learning data for up to `[N]` schools |
| 2. Necessity | Each field mapped to a purpose; no field collected “just in case” |
| 3. Categories | Identity, attendance, assessment, accessibility profile, guardian contact, messages |
| 4. Data subjects | Children (majority), guardians, staff |
| 5. Risks | Unauthorised access, cross-tenant leak, over-retention, AI mis-simplification, account takeover |
| 6. Likelihood/impact | Cross-tenant leak: low likelihood, very high impact. Account takeover: medium, high |
| 7. Measures | Tenant isolation, revocation, CSRF, rate limits, audit logs, backups, staff training |
| 8. Residual risk | Accepted by: `[NAME]`, date `[DATE]` |
| 9. Consultation | Guardian focus group `[DATE]`; teacher consultation `[DATE]` |
| 10. Review | Annually, or after a material change or breach |

**Status:** not written. Required before the first school with real learners.

---

## 4. RETENTION SCHEDULE (proposed)

| Data | Retention | Basis |
|---|---|---|
| Active learner record | While enrolled | Service delivery |
| Attendance and results | 7 years after leaving | School record obligation |
| Guardian contact | While linked, plus 12 months | Communication |
| Messages | 24 months | Support and dispute resolution |
| Consent records | 7 years after withdrawal | Proof of consent |
| Erasure log (no PII) | Permanent | Evidence |
| Audit log | 24 months | Security |
| Backups | 35 days rolling | Recovery |
| AI generation logs | 90 days, no learner identifiers | Quality and cost |
| Support tickets | 24 months | Service history |

**Status:** proposed. The code implements account erasure and a retention sweep (`retention_runs`);
it does not yet implement the full schedule, especially per-learner records.

---

## 5. INCIDENT RESPONSE POLICY

| Phase | Action | Owner | Time |
|---|---|---|---|
| Detect | Alert, report, or observation | Anyone | Immediately |
| Triage | Classify P1/P2/P3; is personal data involved? | Founder | 1 hour |
| Contain | Revoke sessions, disable account, isolate service | Engineering | 4 hours |
| Assess | Who is affected, what data, what risk | Founder + counsel | 24 hours |
| Notify | School (within 48 h per DPA); ODPC within 72 h if required; data subjects if high risk | Founder | Per law |
| Recover | Restore service, verify integrity | Engineering | Target 24 h |
| Review | Written post-incident report, actions with dates | Founder | 10 working days |

**Contact list:** `[FOUNDER]`, `[ENGINEER]`, `[COUNSEL]`, hosting support, `[INSURER]`.
**Status:** policy only. No on-call rota and no rehearsed drill.

---

## 6. VENDOR REGISTER

| Vendor | Purpose | Data seen | Location | DPA? | Status |
|---|---|---|---|---|---|
| Render | Backend hosting | All application data in transit | US/EU (confirm) | No | To sign |
| Netlify | Frontend hosting | No learner data (static assets) | US | No | To sign |
| Managed PostgreSQL host | Database | All application data | Confirm | No | To sign |
| Groq | AI inference | Lesson text, level codes | US | No | To sign / evaluate |
| Safaricom Daraja | M-Pesa | Phone number, amount | Kenya | Safaricom terms | Not onboarded |
| Africa’s Talking | SMS | Phone number, message | Kenya | Terms | Not onboarded |
| SMTP provider | Email | Email address | Confirm | Terms | Not configured |
| Cloudflare R2 | File storage | Uploaded documents | Global | Terms | Not configured |
| Sentry | Error tracking | Stack traces; may contain identifiers | US/EU | No | Not configured |
| Langfuse | AI tracing | Prompts and outputs | EU/US | No | Optional |

**Rule:** no vendor gets learner names or contacts if a pseudonymous alternative exists.

---

## 7. AI GOVERNANCE POLICY

1. **Purpose.** AI simplifies text, generates practice questions and answers learner questions. It
   does not diagnose, label, grade a child’s ability, or make decisions with legal effect.
2. **Human oversight.** A teacher may review and reject any AI-generated lesson. AI output is marked
   as generated.
3. **Data minimisation.** Prompts carry lesson text and adaptation codes, not names, contacts or
   admission numbers.
4. **Age-appropriate output.** Prompts constrain tone and content. Output is checked against a
   schema and a safety filter before display.
5. **Honesty.** If the provider fails, the learner sees a neutral error, never fabricated content.
6. **Cost control.** A monthly budget and per-request cap apply. Usage is logged without learner
   identifiers.
7. **Evaluation.** A sample of outputs is reviewed monthly for accuracy and bias by a teacher panel.
8. **Incident.** A harmful output is reported, the sample is quarantined, and the prompt is revised.
9. **Vendor change.** Changing the AI provider requires a DPIA update and 30 days’ notice to schools.

**Status:** policy draft. Teacher review gate and output safety filter are **not implemented**.

---

## 8. SECURITY POLICY (summary)

| Area | Rule |
|---|---|
| Access | Least privilege; admin accounts limited; review quarterly |
| Passwords | Hashed (BCrypt); minimum length enforced; no shared accounts |
| Sessions | Short-lived access token; refresh rotation; revoke on erasure |
| Secrets | Environment only; never in git; rotate on staff change |
| Devices | Full-disk encryption; screen lock; no learner data on personal devices |
| Backups | Daily; encrypted; restore tested quarterly |
| Logging | No passwords, tokens or learner names in logs |
| Vendors | DPA before data; annual review |
| Training | All staff read this policy; annual refresher |
| Testing | Dependency audit monthly; penetration test before 20 schools |

**Status:** summary. A full policy with owners and review dates is needed before the first school.
