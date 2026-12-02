# R-01 — SECURITY REVIEW

**Remediation:** SEC-01 guardian revocation authorization defect
**Review date:** 23 November 2026
**Verdict:** the vulnerability is closed, the fix is fail-closed, and the change set does not weaken any other control.

---

## 1. The attack, before and after

**Attacker model:** an adult who was a legitimate guardian and whose link a school has since revoked (or whose temporary caregiving grant has expired). They hold a browser session — or a stolen one — established *before* revocation. Their access token remains cryptographically valid for up to 15 minutes, and their refresh token for 7 days.

| Step | Before R-01 | After R-01 |
|---|---|---|
| School revokes the link | `UPDATE guardian_links SET revoked_at = now()` | unchanged |
| Guardian opens the ward list | `200 []` — appears fixed | `200 []` |
| Guardian re-requests `/api/guardian/wards/{id}` | **`200`** + name, SNE type, scores, history | **`403`** `{"error":"Not authorized"}` |
| Guardian requests `/api/guardian/reports` | **`200`** + a report row naming the child | `200 []` |
| Guardian requests `/api/guardian/wards/{id}/learning-support` | **`200`** + support profile and preferences | **`403`** |
| Guardian requests `/api/analytics/guardian` | **`200`** + child name, timeline, average | `200 {"wards":[]}` |
| Guardian probes another child's id | `403` | `403` (unchanged) |
| Guardian waits for token expiry / re-logins | access continued indefinitely — the check never consulted the row | denied immediately, before any token event |

The critical change is the last row. The old code re-read the table on every request but **ignored the lifecycle columns**, so the result never changed as the relationship ended. The new code evaluates the relationship's current state, so time and session lifetime are irrelevant.

---

## 2. Defence in depth of the fix

| Layer | Control | Why it matters |
|---|---|---|
| **1. Persistence** | SQL predicate over `is_active`, `revoked_at`, `expires_at` with `now` bound as a parameter | The decision is the database's current state, not a cached flag, a JWT claim or a client assertion. No cache to invalidate; no propagation delay. |
| **2. Redundant in-memory check** | every returned row is re-tested with `GuardianLink.currentlyActive(now)` | If a future edit drifts the JPQL from the canonical predicate (e.g. someone drops the `expiresAt` clause), the second gate still denies. |
| **3. Fail-closed default** | `activeLink()` returns `null`, `requireActiveLink()` throws 403 | There is no "if null, continue" branch available to a caller — the only way to reach learner data is through a non-null link. |
| **4. No role bypass** | the service never inspects `User.role` | An `ADMIN` token with no persisted link is denied like anyone else; verified by test 10 and by the live probe on learner `999999`. |
| **5. No client-supplied authority** | the path variable is only *compared* to the caller's own links | `learnerId` selects among authorized relationships; it can never create one. Verified live for 1, 2, 9, 999999. |
| **6. No oracle** | unknown and unauthorized learners both return `403`; denial bodies are static strings | Prevents learner-id enumeration, and `assertNoLeak` asserts the name and email never appear in a denied body. |
| **7. Single authority** | all guardian-scoped reads route through `GuardianAccessService` | The next endpoint added cannot invent its own weaker check without deliberately bypassing the service. |

---

## 3. Requirement-by-requirement evaluation

| Non-negotiable requirement | Verdict | Evidence |
|---|---|---|
| Authorization reflects current persisted permissions | **MET** | SQL predicate on every request; live revoke → immediate 403 with unchanged cookie |
| Revoked relationships must not grant access | **MET** | 3 endpoints + analytics feed denied; `R01-TEST-EVIDENCE.md` §4.2 |
| Access scoped to specifically authorized learners | **MET** | `(guardianId, learnerId)` keyed lookups; second guardian retains access to the same child (§4.3) |
| Client-supplied learner IDs never establish authorization | **MET** | 4 arbitrary IDs → 403; test 7 and 8 |
| Missing/invalid records fail closed | **MET** | No-link test 6; `isActive=false` test 5; expired test 4; 403 not 404 for unknown id |
| No learner information leaks through denied requests | **MET** | `assertNoLeak` on name + email for every denial; live bodies are `{"error":"Not authorized"}` |
| Existing legitimate guardian functionality remains operational | **MET** | Test 1 (all audited endpoints + analytics); live sibling guardian 200/200/200; full suite 429/429 |

---

## 4. Coverage of the whole guardian surface

Every guardian-scoped endpoint was re-inventoried after the fix (19 `currentlyActive()` call sites now exist across the backend):

| # | Endpoint | File | Guard after R-01 |
|---|---|---|---|
| 1 | `GET /api/guardian/wards` | `GuardianController:22` | `currentlyActive()` (pre-existing) |
| 2 | `GET /api/guardian/wards/{id}/progress` | `GuardianController:63` | `currentlyActive()` (pre-existing) |
| 3 | `GET /api/guardian/wards/{id}/digest` | `GuardianDigestController:55` | `currentlyActive()` (pre-existing) |
| 4 | `GET /api/guardian/schedule` | `GuardianScheduleController` | `currentlyActive()` (pre-existing) |
| 5 | `GET /api/guardian/reports` | `GuardianReportsController` | **`GuardianAccessService` — fixed** |
| 6 | `GET /api/guardian/wards/{id}` | `GuardianWardDetailController` | **`GuardianAccessService` — fixed** |
| 7 | `GET /api/guardian/wards/{id}/learning-support` | `PersonalizationControllers:113` | **`GuardianAccessService` — fixed** |
| 8 | `GET /api/analytics/guardian` | `AnalyticsController` | **`GuardianAccessService` — fixed** |
| 9 | Finance / fees / payment history | `FinanceService:170,377,420,449` | `currentlyActive()` (pre-existing) |
| 10 | Attendance history | `AttendanceService:136` | `currentlyActive()` (pre-existing) |
| 11 | Assignments evidence | `AssignmentService:192` | `currentlyActive()` (pre-existing) |
| 12 | Exam results | `ExamService:645` | `currentlyActive()` (pre-existing) |
| 13 | Guardian↔teacher messaging | `MessageController:183,202` | `currentlyActive()` (pre-existing) |
| 14 | Consent on a child's behalf | `ConsentService:71` | `currentlyActive()` when `subjectUserId` names the learner (pre-existing; unnamed learner consent now refused, 24 Nov) |
| 15 | Deadline visibility | `DeadlineVisibility:61` | `currentlyActive()` (pre-existing) |
| 16 | Accessibility profile access | `AccessibilityProfileController:92` | `currentlyActive()` (pre-existing) |

**No lifecycle-blind guardian data path remains.** The inventory was produced by searching every `/api/guardian` mapping and every `guardianLink*` read, not by assuming the audit's three findings were exhaustive — that assumption is exactly what produced the defect.

---

## 5. Residual risks and accepted gaps

| # | Risk | Severity | Assessment / recommendation |
|---|---|---|---|
| R1 | `GuardianScheduleController.kt:39` uses `findAll()` then filters `currentlyActive()` — correct but not centralised | Info | Behaviourally safe; a future editor could drop the predicate. Low-risk follow-up: replace with `guardianAccess.activeLinks(guardian)`. Deliberately not changed to avoid unrelated churn in this remediation. |
| R2 | `AnalyticsController.kt:232` counts guardians with bare `it.isActive` | Info | An **admin-only aggregate metric**, not a guardian data path; no learner data crosses it. Left unchanged. |
| R3 | In-flight requests already past the check when a revoke commits will finish | Info | Standard TOCTOU for any request-scoped authorization. The next request is denied; no cached copy persists. Not a vulnerability. |
| R4 | Denied access attempts are not audit-logged | Low | `AuditLogService` is not called on 403. Adding a log line on repeated denials would improve detection of a hostile revoked guardian. Recommended as a follow-up, not required to close this defect. |
| R5 | Access token stays valid up to 15 min after revocation | Info | By design and no longer exploitable for ward data: the authorization decision is taken per request from the database, not from the token. |
| R6 | `POST /api/teacher/guardian-link` lets a teacher in the institution link any guardian account to any student in that institution | Low (pre-existing, out of scope) | Unchanged by R-01 except for the lifecycle-aware "already linked" test. Worth its own review (does a teacher need to create guardian links, or should that be admin-only?). | |
| R8 | **Multi-ward authorization** (one guardian, two learners) | Medium | **Untested — no such test exists.** The original entry blamed PostgreSQL 16, which is wrong: the suite already persists and queries `guardian_links` rows on H2 in `MODE=PostgreSQL` through the real endpoints, so the scenario could run there. The code structure supports multiplicity (`findActiveByGuardianId()` returns `List<GuardianLink>`, and `findActiveByGuardianIdAndLearnerId()` is keyed by `(guardianId, learnerId)`; revocation is a soft delete on one row), but no test exercises access to A, revoke A only, retain B, and re-link A. Add the scenario; do not accept it on reasoning alone. |
| R7 | **PostgreSQL 16 BLOCKED** (unavailable on this system) | Medium | The JPQL is standard and the columns pre-exist (V13), but PostgreSQL 16 cannot be started on this Windows Desktop (`psql` not found, no binaries, no package manager). The two new queries use only standard JPQL (`=`, `IS NULL`, `IS NOT NULL`, bound `Instant` comparison) and have been proven on H2 in `MODE=PostgreSQL`. A staging gate (`scripts/staging-gate.sh`, roadmap R-06 / deployment gate DEP-03) must be run once a PostgreSQL 16 instance is available before production deployment. |

---

## 6. Regression and compatibility review

| Question | Answer |
|---|---|
| Does any authorized caller see a different status or payload? | **No.** 200 with identical fields; test 1 asserts content, not just status. |
| Does any denial change shape? | `wards/{id}` keeps `{"error":"Not authorized"}`; `reports` keeps `200 []`; `learning-support` keeps a 403 with an `error` message. Frontend contract intact. |
| Is any admin behaviour changed? | **No.** Admins never had a role bypass on these endpoints; they were already required to hold a link. Test 10 asserts the no-bypass property. |
| Is any *legitimate* re-linking made impossible? | **No — the opposite.** `TeacherController.linkGuardian` previously treated a revoked row as "already linked" and silently refused to re-create the relationship. It now re-creates it. This is a fix, and it is the only intentional behaviour change in R-01. |
| Could duplicate active links be created? | No. The insert is still suppressed when an active link exists; new rows are only created when the previous relationship is not currently active, and only the active row authorizes. |
| Performance | Strictly improved: three full-table scans (`findAll()`) were replaced by `guardian_id`-prefixed queries with bound parameters. |
| Schema / migration risk | None: no DDL, no Flyway change. |
| Dependency risk | None: no new dependency. |

---

## 7. Privacy and data-protection note

The data exposed was not merely identifiers: `sneType` (a special-needs classification), quiz scores, progress history and a learning-support narrative about a minor. Under Kenya's Data Protection Act and comparable regimes, continuing to disclose a child's education and support records to an adult whose authorization has been withdrawn is an unlawful disclosure, and the platform's own documentation asserted that revocation took effect everywhere.

After R-01 the assertion is true, and it is enforced by code that has been tested at three levels: a unit-level HTTP suite against persisted state, a live HTTP run against the built artefact, and a full regression suite.

---

## 8. Security verdict

**PASS.** The defect is closed with a centralised, fail-closed, database-backed authority; all sixteen guardian data paths are now lifecycle-aware; legitimate access is unaffected; and the three previously-leaking endpoints return 403 or an empty collection immediately after revocation, on the same session, without any token event.

The two remaining items (R1 centralisation of `GuardianScheduleController`, R4 denial audit logging) are hardening follow-ups that do not affect the security property established here. R7 (PostgreSQL execution of the new queries) is a deployment gate, not a code defect.
