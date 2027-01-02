# Elekeza — Product, Pilot and Founder Handover

**Owner:** Harrison Muturi, Founder and CEO, AD Group Africa.
**Engineering reviewer:** Engineering.
**Last verified:** 2026-12-30, branch `consolidation/2026-11-19`.
**Classification:** engineering baseline complete for review; not pilot-ready or production-ready.

## 1. What Elekeza is

Elekeza is an inclusive learning and education infrastructure platform for the Kenyan CBC context. It combines accessible learning, learner support, school operations, guardian connection and educational intelligence, with the learner at the centre.

**It is not:** a diagnostic tool, a therapist, a replacement for teachers or guardians, or a transport product (Safiri is separate). It never makes clinical claims. Support-needs data is never treated as a diagnosis.

The product serves three relationship models: A (independent learner), B (learner with guardian) and C (school, teacher and guardian around the learner).

## 2. Roles and workflows

| Role | They can now | Limits |
|---|---|---|
| **Learner** | Register or sign in; open assigned lessons; read with text-to-speech; answer quizzes scored on the server; take exams with timer and autosave; submit assignments; track progress; set How I Learn preferences; use the tutor when AI is configured | Some AI features need a real provider key; offline preference sync is not built; the tutor never invents an answer |
| **Teacher** | View assigned classes and learners; create classes and enrol learners; upload content for simplification; check the lesson and its quiz answers, then assign it; record attendance; create and grade assignments; review quiz results; view learning-support signals; message guardians (in-app) | External SMS and email need provider credentials; class insights show persisted data only |
| **Guardian** | See linked wards only; view progress, attendance, assignments and fees; receive in-app messages; use consent controls; request account erasure; export personal data | Guardian self-registration is not built (school-provisioned by design); external delivery is mock-only; ward-level export is not self-service |
| **School admin** | Register a school; manage staff (one-time passwords); import learners from CSV; manage classes, attendance, timetable, fees and reports; approve or revoke guardian links; export or erase a managed account in its own school | No school-wide export; live payments need Daraja; approval by platform admin applies when enabled |
| **Platform admin** | Approve, suspend or reactivate schools; administer users; view AI usage and quotas; review payment reconciliation; view delivery health, integration health, backups and orphaned uploads; export or erase accounts | No MFA; no central monitoring or alerting |

**Critical workflows verified by the backend/API suites in this pass:** login, session refresh and logout; role and tenant denials; guardian link revocation; CSV learner import (13 regression tests); class creation; messaging; exam autosave and replay protection; the platform-admin API suite; and the new privacy export and school-scoped erasure. **Browser coverage is not current:** the 52-test Playwright suite last passed before this pass (52 passed, 1 flaky on 2026-12-30); it could not be re-run here because the host disk is full. Offline quiz queue/sync and the school-admin screen journeys are covered by that browser suite, not by this pass.

**Known workflow gaps:** live password-reset email, live SMS, live payments, live AI lessons, and the Android app on a physical device.

## 3. Module status

| Capability | State | Note |
|---|---|---|
| Auth, sessions, CSRF, RBAC, tenancy | Implemented and verified | Backend suite, live probes, browser login |
| Institution registration and approval | Implemented and verified | Approval flow tested at API level |
| CSV learner import with guardians and one-time credentials | Implemented and verified | Grade, SNE and guardian fields persisted; invalid rows rejected |
| Public homepage | Implemented | At `/`, with a sample lesson visitors can switch between styles; signed-in people go to their own home. Wording follows section 9 |
| Learning content, lessons, quizzes, exams, assignments | Implemented and verified | Server-scored; answer keys protected |
| Progress, mastery, gamification, reports | Implemented | Built from persisted rows; full real-vs-demo audit of every chart is pending |
| Accessibility and presentation profile | Implemented | Automated checks only; no learner or specialist validation yet |
| Guardian wards, digest, fees, messaging | Implemented | In-app only; delivery adapters mocked |
| Finance and M-Pesa states | Implemented, live blocked | Mock mode honest; no sandbox transaction |
| AI simplification, quiz generation, tutor | Implemented, live blocked | Deterministic fallback and fail-closed auth verified |
| Platform administration | Implemented | API verified; dedicated browser tests for newer screens are missing |
| Privacy: consent, retention, erasure, export | Implemented and verified | Export and school-scoped erasure added 2026-12-30 |
| SMS, email, R2 storage | Implemented, live blocked | Credentials absent |
| USSD | Internal contract implemented | Disabled by default; no telecom provider; no live integration |
| Kiswahili | Partial | Dictionary toggle only |
| Offline use | Implemented | Lessons and quizzes that were opened once work without internet; quiz answers sync later. Checked on a production build by `.github/workflows/acceptance.yml` |
| Android | Test build | Built and used on an emulator in CI. Not tested on a physical device, not signed for the Play Store |
| USSD in the product | Interface only | Not claimed as a delivered channel |
| Government portal, marketplace, therapist portal, device MDM | Planned | Not built; not claimed |

## 4. Accessibility and inclusive learning

**Target learners:** approximately 7–16 years, including learners with cognitive, sensory and motor support needs. Elekeza changes how learning is presented; it does not label or diagnose a child.

| Need area | What the product does | Honest status |
|---|---|---|
| Reading difficulties | Bundled OpenDyslexic font, text scaling, three text-spacing levels (font and wide spacing start on for dyslexia), chunked sections, read-aloud, CLEARER, STEP_BY_STEP and SPACED adaptations | Built; not validated with learners |
| Attention and cognitive load | One primary action per screen, calm mode, one lesson part at a time, shorter menus, break reminders, quizzes that wait, forgiving feedback | Built; design review and user testing pending |
| Motor access | Large targets, keyboard operability, no precision gestures, no timed lesson gates | Built; switch access not tested |
| Language | Simplified wording; partial Kiswahili toggle; Kiswahili lessons get Kiswahili AI output, quizzes and tutor replies | Partial. Menus and built-in tutor messages are English. A Kiswahili teacher has not reviewed the AI instructions (`ai-elewa/prompts/sw/`, `utils/language.py`, the Kiswahili rules in `endpoints/quiz.py` and `endpoints/tutor.py`) or real output; do this before learners use it |
| Who can change support | The school records the support need of its learners; a parent records it for a child who learns at home. A learner can choose only once, during setup, if nobody has. Those adults can also set the easy-read font and text spacing; every other screen setting is the learner's, and the learner can change the font and spacing back | Built; not tried with families |
| Starting settings per support need | On sign-in the screen is set up from the recorded need, then from the learner's own choices, which always win. Rules: `frontend/src/features/accessibility/settings.ts` | Built; not reviewed by a special-needs teacher and not tried with learners |
| Rewards | Points, levels, badges, streaks, a daily goal and a celebration after a quiz. One setting turns all of it off; it starts off for the autism profile. A calm or still screen gets one quiet line instead of the celebration. No leaderboards, timers or lost points | Built; not tried with learners |
| Low bandwidth and offline | A page the learner opened, its lesson and its quiz are kept on the device; quiz answers wait and sync; data is emptied at sign-in and sign-out | Checked with simulated 2G and 3G. Needs https (or localhost). Lessons never opened, exams, assignments and the tutor need internet. Not measured on a real mobile network |
| Text-to-speech | Browser Web Speech API; server preference gate | Works only where the browser or device provides voices; no recorded human audio |
| Screen readers | Semantic HTML, skip link, labels, aria-live, focus return | Automated axe checks passed on tested surfaces; no manual NVDA or VoiceOver walkthrough |

**Not claimed:** WCAG 2.1 or 2.2 conformance, disability-specific suitability, clinical benefit or learning-outcome gains. Engineering checks do not replace validation by educators, specialists and learners. That validation is a pilot task.

**Low-bandwidth design rules for the pilot:** test on a throttled 2G/3G profile; cache only safe read data; never cache another learner's data; treat offline answers as pending, not completed; show clear sync status.

## 5. Pilot acceptance requirements

Use this list to decide whether a pilot can start. It replaces the earlier 28-point matrix, with the 2026-12-30 position.

| # | Requirement | Status on 2026-12-30 | Owner |
|---|---|---|---|
| 1 | Reviewed commit on the delivery branch | Verified when this document is committed | Founder review |
| 2 | PostgreSQL 16+ clean migration gate | **Open**; verified on 15.17 only in this pass | Engineering + host |
| 3 | Docker image builds and compose starts | **Open**; Docker daemon down | Engineering + host |
| 4 | Backend, frontend, AI offline suites pass | Verified on 2026-12-30 | Engineering |
| 5 | Browser journeys pass | **Not completed in this pass** — host disk full; see FINAL_DELIVERY_REPORT §4 | Engineering |
| 6 | Public host, domain, TLS, secure cookies | **Not done** | Founder authorises, engineering deploys |
| 7 | SMTP configured; one real password reset completes | **Open** (credential) | Founder + engineering |
| 8 | Backup schedule, offsite copy, restore drill on the host | **Open** (drill passed locally) | Engineering |
| 9 | Live AI provider verified, or pilot uses labelled deterministic mode | **Open** (credential and ship approval) | Founder + engineering |
| 10 | Payment position approved (live Daraja or fees outside product) | **Founder decision** | Founder |
| 11 | Tenant isolation, RBAC, guardian revocation, CSRF | Verified | Engineering |
| 12 | Data export endpoint | **Implemented and tested** 2026-12-30 | Engineering |
| 13 | Erasure for a learner by school admin or platform admin | **Implemented and tested** 2026-12-30 | Engineering |
| 14 | Guardian or learner self-service per-learner erasure | Not built; requests go through the school admin | Product decision |
| 15 | Legal: DPIA, ODPC registration as needed, school DPA, guardian consent, privacy notice | **Open**; drafts only, counsel required | Founder + counsel |
| 16 | Named incident and support contacts; runbook walkthrough | **Open** | Founder |
| 17 | Manual keyboard and screen-reader audit | **Open** | Engineering + pilot partner |
| 18 | Real-user accessibility validation | **Open**; pilot activity | Pilot partner |
| 19 | Low-bandwidth and offline reload check | Automated check in `acceptance.yml`; a school-site check is **Open** | Engineering + pilot partner |
| 20 | Explicit go-live authorisation | **Open** | Founder |

## 6. External integrations

No live provider integration is complete. Provider prices were not quoted in this pass; treat any cost as unverified and get a written quote before commitment.

| Integration | Business purpose | Technical purpose | Built | Missing | Credentials / provider | Owner | Test to accept |
|---|---|---|---|---|---|---|---|
| AI provider (Groq, OpenAI, Anthropic or Google) | Real simplified lessons and tutor help | LLM calls from the AI service | Client, pipeline, usage records, fail-closed auth, mock fallback | Key, live round-trip, cost cap, written approval for the auth fix | `AI_API_KEY`, `AI_PROVIDER`; provider account | Founder supplies, engineering verifies | One real lesson upload and one tutor reply; usage row recorded; bad key fails honestly |
| M-Pesa / Daraja | School fee collection | STK push, callback, ledger, receipts | Payment states, idempotent callback, reconciliation queue, mock mode | Daraja app approval and credentials; public HTTPS callback; edge signature check; sandbox acceptance | `MPESA_*`, `FEES_MPESA_MODE=live`; Safaricom | Founder supplies, engineering verifies | Sandbox payment creates one record; duplicate and forged callbacks handled |
| SMS (Africa's Talking) | Guardian and teacher notices | Send SMS, delivery reports | Provider client, delivery ledger, retries, DLR endpoint | Credentials and sender ID approval; sandbox test | `AFRICA_TALKING_*`, `SMS_PROVIDER=real` | Founder supplies | One sandbox SMS, one DLR, one retry |
| SMTP email | Password reset and account notices | Transactional email | JavaMail provider, delivery records, mock mode | SMTP account, verified sender; one real reset | `MAIL_*`, `EMAIL_PROVIDER=real` | Founder supplies | Forgot-password to inbox, reset succeeds, sessions revoked |
| Cloudflare R2 | Durable file storage | Store uploads with private signed access | S3 client, presigner, tenant keys, local fallback | Account, bucket, keys; live check | `CLOUDFLARE_R2_*`, `STORAGE_PROVIDER=cloudflare_r2` | Founder supplies | Upload, read, delete, private access, tenant isolation |
| USSD aggregator | Reach feature phones | USSD menu callback | Internal callback, stateless menu, shared-secret auth, unit tests | Contracted aggregator, short code, provider adapter, sandbox session tests | `USSD_ENABLED`, `USSD_SHARED_SECRET`; aggregator | Founder decides and contracts; engineering integrates | Dial short code, see persisted progress, bad number refused |
| Hosting (Render + Netlify or compose host) | Run the service | Deploy backend, AI, frontend, database, TLS | Blueprints and compose files | Host, domain, DNS, TLS, secrets, deployment authorisation | Hosting account | Founder authorises | Health UP, login works, CORS restricted, HTTPS valid |
| Observability (Sentry, Langfuse or equivalent) | Detect errors and slow paths | Error and AI tracing | Health endpoints only | SDK wiring, DSN, alert rules | `SENTRY_DSN_*`, `LANGFUSE_*` | Founder approves account; engineering wires | One test error appears; alert is delivered |

## 7. Founder handover

### Category 1 — Engineering complete (no external input needed)

- Code baseline on `consolidation/2026-11-19`: backend, frontend, AI service, migrations V1–V23, tests and build scripts.
- Documentation consolidated into six files under `docs/`.
- Automated tests and production builds run on 2026-12-30 (results in FINAL_DELIVERY_REPORT §4).
- Local release tooling: `scripts/staging-gate.sh`, backup and restore drill, synthetic demo data.
- Privacy controls: consent, retention, account erasure, school-scoped erasure and personal-data export.
- USSD internal contract and tests, disabled by default.
- Honest failure paths: AI fallback, mock provider modes, production safety guard, fail-closed AI and USSD auth.

### Category 2 — External integrations

See §6. Each needs a founder decision, a provider account or credentials, and then an engineering verification. The highest-value order for a pilot: host with TLS → SMTP → backups → AI key (or explicitly stay on deterministic mode) → payment position → SMS → storage → USSD → observability.

### Category 3 — Founder business decisions (not made here)

No business, legal, ownership or financial decision was made in this work. The following need the founder:

1. Business model and which modules are sold first.
2. Pricing and revenue streams. Earlier drafts mention figures as hypotheses only; no price is approved.
3. Payment structuring: live M-Pesa, manual invoicing, or fees kept outside the product.
4. School and institutional contracts; pilot school selection.
5. Company structure and registration.
6. Cap table, equity and share allocation.
7. Governance and share agreements.
8. External investment needs.
9. Operating budget and staffing.
10. Financial projections and cost ceilings for providers.

Draft commercial materials exist in `docs/archive/previous-sets/commercial/`: business plan, sales strategy, legal templates, financial model HTML, revenue charts and presentation. They are **unapproved drafts**, not legal or financial advice. The compliance policy drafts are in `docs/archive/previous-sets/compliance/`.

### Category 4 — Post-development operations

- Hosting and recurring costs: hosting tier, managed PostgreSQL, offsite backup, object storage, SMS, email, AI usage, domain and TLS. Get written quotes; none are verified here.
- Monitoring and alerting, error tracking, security updates and dependency review.
- Backups: schedule, offsite encrypted copy, monthly restore drill, named owner.
- Support: school support process, response times, incident contact, data-protection contact.
- Data governance: retention schedule, DPIA, access reviews, erasure and export procedure.
- Training: school admin, teacher and guardian onboarding materials; support guides.
- Incident management: policy draft exists in the compliance archive; named contacts are still needed.
- Maintenance: annual security review, dependency upgrades, PWA replacement, accessibility re-test.

### Category 5 — Founder-led next stage

1. Review the code changes and this documentation; approve or request changes.
2. Decide the pilot host and authorise deployment.
3. Plan the pilot: school selection, class group, duration, success measures, consent and safeguarding process.
4. Run physical-device testing (Android shell, low-end phones, screen readers, keyboard) with the pilot partner.
5. Lead institutional engagement and partnerships.
6. Approve the price, contract and payment route.
7. Authorise go-live and commercial launch.

## 8. Legal and data-protection position

Elekeza processes children's data. Technical controls exist: access control, tenancy, consent records, retention sweeps, erasure, export, minimal logging and no clinical claims. These controls do **not** establish legal compliance.

Still required under Kenyan law and school policy, with qualified counsel: DPIA, ODPC registration where applicable, lawful basis and guardian consent, school data-processing agreement, privacy notice, retention policy approval, cross-border transfer review for hosting and AI providers, and incident response contacts. Do not use real child data until the school agreement, consent and data-protection review are signed.

## 9. Claims rules

Do not claim any of the following without new evidence: live AI, live payments, delivered SMS or email, a live USSD channel, pilot or production readiness, legal compliance, customers, contracts, revenue, approvals, partnerships, validated accessibility outcomes, or the 28-CSV / 5,787-learner dataset (not present in this repository).
