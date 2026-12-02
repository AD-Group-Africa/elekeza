# ELEKEZA — FEATURE COMPLETION MATRIX

**Audit date:** 23 November 2026 · **Tree:** `consolidation/2026-11-19` @ `fa6e7aa` + 11 uncommitted paths

**How to read this document.** "Shipped" without qualification means *executed and observed working against a real backend and database* (either the backend suite, the Playwright suite, or a live `curl` probe this session). "Mock-backed" means the code path exists and is exercised, but the external provider is a stub — it works, and it does not do the real-world thing. Nothing in this matrix is credited on the basis of a file existing.

**Scale of the codebase (measured, `grep`/`find`):**

| Metric | Count |
|---|---|
| Backend controller classes (`@RestController`) | 46 (41 named `*Controller.kt`) |
| HTTP route mappings (method-level) | 190 |
| Class-level `@RequestMapping` prefixes | 47 |
| `@PreAuthorize` guards | 124 |
| Flyway migrations | 21 (V1→V21) |
| Backend test classes / tests | 64 / 417 |
| Frontend route pages (`page.tsx`) | 61 |
| Frontend unit tests | 84 (12 files) |
| Browser E2E tests | 52 |
| AI service endpoints | 4 routers (`simplify`, `quiz`, `process`, `tutor`) |

---

## 1. Legend

| Mark | Meaning |
|---|---|
| ✅ **VERIFIED** | Exercised end-to-end this session; observable behaviour correct |
| 🟡 **PARTIALLY VERIFIED** | Real code, partially exercised, or correct-but-incomplete |
| ⚪ **MOCK-BACKED** | Works against a stub provider; the real integration is unproven |
| 🔶 **SCAFFOLD** | Route/UI exists but shows a "coming soon" surface |
| ❌ **NOT IMPLEMENTED** | No functional implementation |
| ⛔ **FAILED** | Implemented but observed to behave incorrectly |

---

## 2. ELEKEZA LEARN

| Feature | Status | Evidence |
|---|---|---|
| Registration → onboarding (profile, placement, guardian link, complete) | ✅ VERIFIED | `journey.spec.ts`; `SelfRegisteredOnboardingApiTest`; `OnboardingController` |
| Learner home (companion-first dashboard, real data) | ✅ VERIFIED | E2E a11y + journey tests; no console errors asserted |
| Lesson reading (sections, key terms) | ✅ VERIFIED | E2E journey: home → lesson → read |
| Server-scored quizzes | ✅ VERIFIED | E2E journey: practice quiz → score → progress; `QuizReviewTest`, `QuizStartConcurrencyTest` |
| Quiz review | ✅ VERIFIED | route crawl reaches `/quiz/review/[quizId]`; `QuizReviewTest` |
| Exam engine (timer, autosave, immutable submission, attempt limits) | ✅ VERIFIED | `exam.spec.ts`: start→timer→autosave→submit→score; **409 on replay**; `ExamApiTest` |
| Assignments (create, submit, resubmit, grade) | 🟡 PARTIALLY VERIFIED | `AssignmentApiTest`, `AssignmentService`; no browser test of the submit/grade loop |
| Progress + mastery ("what to do next") | ✅ VERIFIED | E2E progress page; `MasteryEngineTest`, `MasteryAuthorizationTest` |
| Gamification (streaks, badges, honest quiz rewards) | 🟡 PARTIALLY VERIFIED | `GamificationTest` + `GamificationController`; not asserted in E2E beyond the progress page |
| Offline quiz queue + sync | ✅ VERIFIED | `offline.spec.ts`: queue → saved-offline → reconnect → sync; "no fake score while offline" |
| AI tutor | ⚪ MOCK-BACKED | `tutor.spec`-adjacent E2E page loads; backend `TutorServiceTest`; `MockAiClient` returns deterministic content. Real provider never called. |
| Kiswahili content / UI language switching | 🟡 PARTIALLY VERIFIED | Seed content exists; no UI language switch (documented limitation) |

---

## 3. ELEKEZA ACCESSIBILITY

| Feature | Status | Evidence |
|---|---|---|
| SNE-typed learner profiles | ✅ VERIFIED | `AccessibilityProfileApiTest`; guardian ward detail returns `sneType: "DYSLEXIA"` live |
| Per-learner accessibility profile (whitelisted keys, no medical codes) | ✅ VERIFIED | `AccessibilityProfileController`; authz test present |
| Presentation toggles (dyslexia font, contrast, calm mode, focus mode, reading ruler/toolbar) | ✅ VERIFIED | E2E preferences page loads and saves; `theme-and-access.spec.ts`; `tokens.test.ts` (10 tests) |
| Text-to-speech | 🟡 PARTIALLY VERIFIED | `useTextToSpeech` hook present; not exercised in automated E2E (browser voice availability varies) |
| Automated WCAG 2.1 AA gate | ✅ VERIFIED | axe-core on 7 surfaces, all pass (`a11y.spec.ts`) |
| AI content adaptation (4-stage pipeline) | ⚪ MOCK-BACKED | `ContentProcessingFlowTest`, `ContentAdaptationService`; response reads `adapted`/`message`. Mock client only — **no real model output was ever produced in this audit**. |
| OCR / image simplification | ⚪ MOCK-BACKED | `test_ocr.py`, `pytesseract` in requirements; needs provider + tesseract binary |

---

## 4. ELEKEZA ERP (institutional)

| Feature | Status | Evidence |
|---|---|---|
| Institution registration → SCHOOL_ADMIN account | ✅ VERIFIED | E2E `attendance-finance.spec.ts:68` ("school onboarding creates SCHOOL_ADMIN"); `InstitutionRegistrationTest` |
| Staff provisioning (seat limits, TEACHER/SCHOOL_ADMIN only) | ✅ VERIFIED | `StaffManagementApiTest`; E2E school-admin modules |
| CSV learner import + guardian linking | 🟡 PARTIALLY VERIFIED | `InstitutionService.importStudentsFromCsv`, `OpenCSV`; no E2E of an actual upload in this session |
| Classes / enrolment | ✅ VERIFIED | `ClassManagementApiTest`; `/classes` route crawled |
| Curriculum hierarchy (area→strand→sub-strand→competency→objective) | ✅ VERIFIED | `CurriculumApiTest`, `/curriculum` page |
| Timetable + conflict detection | ✅ VERIFIED | `TimetableApiTest`, `/teacher/timetable` crawled |
| Attendance register (sessions, unique per class/day) | ✅ VERIFIED | E2E: teacher marks & saves, counts update, learner history reachable; `AttendanceApiTest` |
| Fee structures → charges → payments → allocations → receipts | ✅ VERIFIED (mock money) | E2E: guardian sees fees, balances, payment history; school-admin finance figures render; `FinanceApiTest` |
| M-Pesa STK push + callback | ⚪ MOCK-BACKED | Full state machine + verification logic (`MpesaService`), 8 payment test classes. `stkPush` returns **503** without credentials. **No real money ever moved.** |
| Fee receipt email | ⚪ MOCK-BACKED | `EmailProvider.sendPaymentReceipt`; `EMAIL_PROVIDER=mock` |
| Reports | ✅ VERIFIED | `/guardian/reports` live 200; school-admin reports destination crawled |
| Teacher lesson plans | 🔶 SCAFFOLD | `/teacher/plans` renders `ComingSoon` |
| Teacher ↔ guardian messaging | ✅ VERIFIED | `exhibition-capture.spec.ts` "messaging round-trip"; `MessageControllerTest` |
| Device registry | 🟡 PARTIALLY VERIFIED | `DeviceBillingApiTest`, `DevicesAndBillingApiTest`; `/admin/devices` page; no hardware/MDM |

---

## 5. ELEKEZA INTELLIGENCE

| Feature | Status | Evidence |
|---|---|---|
| Engagement telemetry (append-only, no PII) | ✅ VERIFIED | `EngagementApiTest`, `EngagementController`, V13 table |
| Teacher analytics dashboard | ✅ VERIFIED | E2E teacher progress dashboard renders; `/api/analytics/teacher` role-gated |
| School-admin / platform analytics | ✅ VERIFIED | E2E school-admin + platform admin destinations; `AnalyticsController` scoped by institution |
| Mastery engine | ✅ VERIFIED | `MasteryEngineTest`, `MasteryAuthorizationTest` |
| Competency progress | 🟡 PARTIALLY VERIFIED | `CompetencyProgressController`, V14 schema; no dedicated test class found |
| Support signals (interventions) | ✅ VERIFIED | `SignalCalculatorTest`, `SupportAuthorizationTest`; E2E teacher support panel with mastery evidence |
| AI-generated insights | ❌ NOT IMPLEMENTED | Depends on a real provider; not present as a distinct feature |
| Predictive analytics | ❌ NOT IMPLEMENTED | Documented as roadmap |

---

## 6. ELEKEZA FAMILY (guardian)

| Feature | Status | Evidence |
|---|---|---|
| Guardian ward list | ✅ VERIFIED | E2E + live curl; filters on `currentlyActive()` |
| Ward detail (progress, attendance, scores, SNE type) | ⛔ **FAILED (authorization)** | Works and returns real data — **and keeps doing so after the link is revoked**. Reproduced live (`SEC-01`). |
| Ward daily digest | ✅ VERIFIED | `GuardianDigestTest`; live **403** after revocation (correct) |
| Guardian reports | ⛔ **FAILED (authorization)** | Live **200** after revocation (`SEC-01`) |
| Guardian learning-support summary | ⛔ **FAILED (authorization)** | Live **200** after revocation (`SEC-01`) |
| Fees view + payment history | ✅ VERIFIED | E2E guardian fees; `FinanceService` filters `currentlyActive()` |
| Cross-ward access denial | ✅ VERIFIED | E2E "a guardian cannot open another guardian's ward" |
| Link lifecycle (revoke / restore / temporary expiry) | 🟡 PARTIALLY VERIFIED | Admin UI + service work (live revoke/restore 200; `active` flag flips correctly). **Enforcement is partial** — see the three rows above. |
| Guardian schedule | ✅ VERIFIED | `GuardianScheduleController` filters `currentlyActive()`; page crawled |
| Guardian↔teacher communication | ✅ VERIFIED | Messaging round-trip E2E |
| Notifications with deep links | ✅ VERIFIED | `NotificationServiceTest`; `/notifications` crawled |
| SMS / WhatsApp notifications | ⚪ MOCK-BACKED | `SmsProvider`, `AfricaTalkingSmsProvider`; `SMS_PROVIDER=mock` |

---

## 7. ELEKEZA PLATFORM

| Feature | Status | Evidence |
|---|---|---|
| JWT cookie auth (access 15 m / refresh 7 d, HttpOnly) | ✅ VERIFIED | Live `Set-Cookie` inspection; `JwtTokenTypeTest` |
| CSRF (double-submit, non-XOR) | ✅ VERIFIED | Live 403 → 201; foreign-origin 403 |
| RBAC (5 roles, server-enforced) | ✅ VERIFIED | E2E role guards (learner blocked from admin **and no admin API called**); 124 `@PreAuthorize`; `SecurityConfig` rules |
| Multi-tenancy (application-level `institutionId`) | ✅ VERIFIED | `MultiTenantAuthorizationTest`, `GovernanceRegressionTest`; cross-tenant 404 matrix |
| Login rate limiting | ✅ VERIFIED (in-process) | `LoginRateLimiter`; documented as single-instance only |
| Password reset (hashed, single-use, expiring) | ✅ VERIFIED | `PasswordResetLifecycleTest`; E2E forgot-password non-disclosure |
| Audit logging | 🟡 PARTIALLY VERIFIED | `AuditLogService` calls present across payments/privacy/staff; no test asserts log contents |
| Privacy consent / erasure / retention (V21) | ✅ VERIFIED | `PrivacyConsentErasureRetentionTest`; live consent 403→201 and policy text 200; new uncommitted UI |
| Billing plans / subscriptions / country configs | ✅ VERIFIED | `DeviceBillingApiTest`; public read-only catalogs permit `GET /api/billing/plans`, `/api/countries` |
| Waitlist | ✅ VERIFIED | `WaitlistController` (public), `/waitlist` page |
| Superadmin console | ✅ VERIFIED | E2E platform admin reaches every destination; school admin denied |
| Error reporting / monitoring | ❌ **NOT IMPLEMENTED** | No Sentry SDK in backend or AI despite advertised env vars (`SEC-05`) |
| Redis caching | ❌ NOT IMPLEMENTED (provisioned) | Compose runs Redis; no backend consumer |
| PWA install + service worker + offline | ✅ VERIFIED | `offline.spec.ts`; `sw.js` emitted by build |
| Android app | 🔶 SCAFFOLD | Capacitor WebView wrapper, no native code, unsigned, APK predates tree |
| Government portal | 🔶 SCAFFOLD | `/government` → `ComingSoon` |
| Therapist portal | 🔶 SCAFFOLD | `/therapist` → `ComingSoon` |
| Marketplace | 🔶 SCAFFOLD | `/marketplace` → `ComingSoon` |
| USSD | ❌ NOT IMPLEMENTED | Architecture documents only |

---

## 8. Integrations — the honest status

| Integration | Code | Provider actually contacted | Status |
|---|---|---|---|
| PostgreSQL 16 | Yes | **No** (H2 in every executed test) | ⚪ Prod schema unproven this audit |
| AI / Groq | Yes | **No** (dummy key, mock client) | ⚪ MOCK-BACKED |
| M-Pesa Daraja | Yes, thorough | **No** | ⚪ MOCK-BACKED, 503 without creds |
| Africa's Talking SMS | Yes | **No** | ⚪ MOCK-BACKED |
| SMTP email | Yes | **No** | ⚪ MOCK-BACKED |
| Cloudflare R2 | Yes | **No** | ⚪ MOCK-BACKED |
| Sentry | Env vars only | — | ❌ NOT IMPLEMENTED |
| Langfuse | Client present | No | ⚪ Optional, disabled when host empty |
| Google OAuth | Removed | — | ❌ REMOVED (dead surface) |

**This is the single most important row in the matrix:** *every* external system the product depends on is stubbed in every test that was executed. The platform is genuinely functional end-to-end — with itself.

---

## 9. Completion scoring

Weighted by what a pilot school would actually notice:

| Layer | Weight | Score | Why |
|---|---|---|---|
| Learn | 25% | 90 | Full journey verified; tutor mock-backed |
| Accessibility | 15% | 80 | Profiles + toggles verified; TTS untested; AI adaptation mocked |
| ERP | 20% | 80 | Attendance/finance/classes/curriculum verified; M-Pesa mocked; CSV import untested |
| Intelligence | 10% | 75 | Dashboards + mastery verified; competency partial |
| Family | 15% | 66 | Strong features, but **three ward endpoints leak after revocation** |
| Platform | 10% | 78 | Auth/RBAC/privacy verified; no monitoring |
| Integrations | 5% | 10 | Nothing real was contacted |

**Weighted feature completion ≈ 76%** (22.5 + 12.0 + 16.0 + 7.5 + 9.9 + 7.8 + 0.5 = 76.2).

The number is high because the product genuinely works in-browser with real data. It is not 100% because (a) every third-party integration is a stub, (b) guardian authorization has a reproducible hole, and (c) the production database path was not exercised.

---

## 10. Matrix verdict

**PARTIALLY VERIFIED — a real, working product with a real authorization defect and zero proven external integrations.**

The breadth here is unusual for a pilot: five roles, 61 pages, 190 endpoints, 21 migrations, an exam engine, an attendance register, a fee ledger with allocation semantics, WCAG automation, offline sync and a consent/erasure module. It builds, it runs, and 52 browser tests plus 417 backend tests say so.

Three things must not be glossed over when this matrix is read upward into a launch decision:

1. **Family is the weak layer.** Revocation is enforced on the ward *list* but not on the ward *detail*, *reports* or *support* endpoints. That is a failing feature, not a partial one.
2. **Nothing external is proven.** AI, payments, SMS, email and storage are all stubs. A pilot can run on mocks only if the school is told in writing what will not happen.
3. **The production database is unproven.** Every executed test used H2. The 21 migrations have not run on PostgreSQL in this audit.
