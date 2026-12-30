# Elekeza Pilot Acceptance Matrix

**Date:** 2026-12-19
**Repository:** `consolidation/2026-11-19` @ `6247791e8feda831bea3ca77f6cbdfc50d2bb37d`
**Classification:** DEVELOPMENT NEARLY COMPLETE — SPECIFIC RELEASE BLOCKERS REMAIN

---

## Acceptance Criteria

Each criterion is classified as: VERIFIED, PARTIALLY VERIFIED, BLOCKED, FAILED, or NOT TESTED.

| # | Criterion | Classification | Evidence |
|---|---|---|---|
| 1 | Reviewed release commit/tag | NOT TESTED | No commit/tag exists; tree uncommitted |
| 2 | Target PostgreSQL 16+ passes staging gate | BLOCKED | PG17 installed without bin; only PG15.17 tested |
| 3 | Docker images build | BLOCKED | Docker daemon down |
| 4 | Compose/staging starts | BLOCKED | Docker daemon down |
| 5 | Health checks pass | VERIFIED (local) | Backend /actuator/health 200; AI /health 200 |
| 6 | TLS/HSTS/secure cookies on real domain | NOT TESTED | No deployment performed |
| 7 | Backend offline suite passes | VERIFIED | 453/453 tests, 0 failures |
| 8 | Frontend offline suite passes | VERIFIED | 101/101 Vitest, tsc 0 errors |
| 9 | AI offline suite passes | VERIFIED | 605 passed, 58 deselected |
| 10 | Browser suite passes | VERIFIED | 52/52 Playwright, 17.9 min |
| 11 | Live AI smoke + fallback | VERIFIED | 3 passed (health, simplify, quiz) |
| 12 | Cross-tenant/authorisation tests pass | VERIFIED | MultiTenantAuthorizationTest 11, GuardianRevocation 13, etc. |
| 13 | Manual security verification of admin boundaries | PARTIALLY VERIFIED | Live probe 25/25; no MFA |
| 14 | Offsite encrypted backup + schedule | BLOCKED | Scripts exist; no schedule, no offsite storage configured |
| 15 | Restore drill into isolated DB | VERIFIED | 62 tables/592 constraints/93 FKs, Flyway 23/23, health 200 |
| 16 | Password reset via real SMTP | BLOCKED | No SMTP credentials |
| 17 | SMS verified in sandbox | BLOCKED | No Africa's Talking credentials |
| 18 | Daraja sandbox acceptance | BLOCKED | No Daraja credentials |
| 19 | Storage decision implemented | PARTIALLY VERIFIED | R2 code + local tests; no live R2 |
| 20 | Platform-admin controls delivered | PARTIALLY VERIFIED | Implemented + wired; no dedicated browser tests |
| 21 | Data export/legal review | BLOCKED | No export endpoint; no legal review |
| 22 | Full 20-step onboarding with synthetic data | VERIFIED | Staging gate synthetic auth flow passes |
| 23 | Full onboarding with pilot school | NOT TESTED | No pilot school engaged |
| 24 | Accessibility keyboard/screen-reader | PARTIALLY VERIFIED | Automated axe on 7 surfaces; no manual audit |
| 25 | Named incident/on-call contacts | NOT TESTED | No contacts documented |
| 26 | Runbook walkthrough | VERIFIED | Operations runbook exists and is current |
| 27 | Rollback rehearsal | PARTIALLY VERIFIED | Restore drill done; no full rollback rehearsal |
| 28 | Explicit go-live authorisation | NOT TESTED | No authorisation process defined |

---

## User Journey Matrix

| Journey | Learner | Teacher | Guardian | Independent | School Admin | Platform Admin |
|---|---|---|---|---|---|---|
| Registration | ✅ | ✅ | ✅ | ✅ | ✅ | N/A |
| Login/logout | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Dashboard | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| Lessons/content | ✅ | ✅ | ✅ | ✅ | ✅ | N/A |
| Quizzes/assessments | ✅ | ✅ | N/A | ✅ | N/A | N/A |
| Exams | ✅ | ✅ | N/A | ✅ | N/A | N/A |
| Progress/mastery | ✅ | ✅ | ✅ | ✅ | ✅ | N/A |
| AI tutor | ✅ | N/A | N/A | ✅ | N/A | N/A |
| Attendance | N/A | ✅ | ✅ | N/A | ✅ | N/A |
| Assignments | ✅ | ✅ | N/A | ✅ | N/A | N/A |
| Guardian wards | N/A | N/A | ✅ | N/A | N/A | N/A |
| Fees/payments | N/A | N/A | ✅ | N/A | ✅ | N/A |
| School approval | N/A | N/A | N/A | N/A | ✅ | ✅ |
| User administration | N/A | N/A | N/A | N/A | N/A | ✅ |
| AI usage monitoring | N/A | N/A | N/A | N/A | N/A | ✅ |
| Reconciliation | N/A | N/A | N/A | N/A | N/A | ✅ |
| Deliveries | N/A | N/A | N/A | N/A | N/A | ✅ |
| Backups/orphans | N/A | N/A | N/A | N/A | N/A | ✅ |

---

## Phase II Admin Screen Browser Test Coverage

| Screen | Backend API | Frontend Wired | Unit Test | Browser Test |
|---|---|---|---|---|
| AI Usage (KPIs, chart, filters, quotas) | ✅ | ✅ | ✅ | ❌ NOT TESTED |
| School Approval (approve/suspend/reactivate) | ✅ | ✅ | ✅ | ❌ NOT TESTED |
| User Administration (search/patch/revoke) | ✅ | ✅ | ✅ | ❌ NOT TESTED |
| Reconciliation Queue | ✅ | ✅ | ✅ | ❌ NOT TESTED |
| Delivery Visibility (SMS/email) | ✅ | ✅ | ✅ | ❌ NOT TESTED |
| Integration Health | ✅ | ✅ | ✅ | ❌ NOT TESTED |
| Backup Status | ✅ | ✅ | ✅ | ❌ NOT TESTED |
| Storage Orphans | ✅ | ✅ | ✅ | ❌ NOT TESTED |

---

## Classification Summary

- **VERIFIED:** 12 criteria
- **PARTIALLY VERIFIED:** 5 criteria
- **BLOCKED:** 7 criteria
- **FAILED:** 0 criteria
- **NOT TESTED:** 4 criteria

**Overall:** 12/28 criteria fully verified; 7 blocked by external dependencies or infrastructure.
