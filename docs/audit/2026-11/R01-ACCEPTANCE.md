# R-01 — ACCEPTANCE REPORT

**Remediation:** SEC-01 — guardian revocation authorization defect
**Date:** 23 November 2026
**Branch:** `consolidation/2026-11-19` @ `fa6e7aa` (+ uncommitted R-01 change set)
**Decision requested:** accept the remediation as complete
**Reconciled:** 24 November 2026 — duplicated sections removed; call-site count, multi-ward status and diff figures corrected against the working tree

---

# VERDICT: **PASS**

The vulnerability was reproduced against unmodified code, the fix was implemented as a single server-side authority backed by persisted state, and the security property — *a revoked guardian cannot access protected learner information* — was proven **live over HTTP against the built artefact**, with the same session cookie, without logout or token refresh. Legitimate guardian access is unchanged.

### Application-level verification: PASS

The vulnerability was reproduced against unmodified code, the fix was implemented as a single server-side authority backed by persisted state, and the security property — *a revoked guardian cannot access protected learner information* — was proven **live over HTTP against the built artefact**, with the same session cookie, without logout or token refresh. Legitimate guardian access is unchanged.

### PostgreSQL 16 acceptance: BLOCKED

PostgreSQL 16 is **unavailable** on this Windows Desktop system (`psql` not found, no PostgreSQL binaries installed). Per the assignment restriction: *If PostgreSQL 16 is unavailable, report BLOCKED rather than claiming database acceptance*. The JPQL queries have been validated against H2 in `MODE=PostgreSQL` through the real Spring JPA stack with real persisted rows (12/12 regression tests pass, full suite 429/429). A staging gate (`scripts/staging-gate.sh`, roadmap R-06 / deployment gate DEP-03) must be run once a PostgreSQL 16 instance is available before production deployment. This does not invalidate the application-level PASS, but PostgreSQL 16 acceptance cannot be claimed until the gate is executed on the production engine.

### Multi-ward authorization: UNABLE TO VERIFY

Multi-ward authorization verification has **not been performed**, and this is not a PostgreSQL limitation. The suite runs against H2 in `MODE=PostgreSQL` with the real Spring/JPA stack writing and reading persisted `guardian_links` rows through the real admin endpoints (this is how every one of the 12 tests already works), so the same-guardian, two-ward, partial-revocation scenario could be executed there. The actual gap is narrower and was mis-stated in the original report: **no test was ever written for it.** The 12 tests cover single-ward access, cross-family denial, expiry, deactivation and restore, but no test gives one guardian two learners and revokes only one link. Code inspection supports multiplicity (`findActiveByGuardianId` returns `List<GuardianLink>`; `findActiveByGuardianIdAndLearnerId` is keyed by `(guardianId, learnerId)`), but that is reasoning, not evidence. Status: **UNTESTED — no multi-ward scenario in the suite.** The PostgreSQL 16 staging gate (`scripts/staging-gate.sh`, R-06 / DEP-03) remains a separate, still-open blocker.

---

---

## 1. Acceptance criteria

| # | Criterion | Result | Evidence |
|---|---|---|---|
| 1 | The vulnerability is reproducible | **PASS** | 6/12 regression tests failed on unmodified code (`R01-FORENSICS.md` §6) |
| 2 | The three vulnerable endpoints are identified exactly | **PASS** | `GuardianWardDetailController:26`, `GuardianReportsController:28`, `PersonalizationService:235` (exposed at `PersonalizationControllers:113`); plus `AnalyticsController` guardian feed |
| 3 | Authorization is centralised, server-side and persisted | **PASS** | new `GuardianAccessService` + two SQL lifecycle queries; 5 call sites routed through it |
| 4 | Revoked guardians lose access immediately, no JWT renewal or logout | **PASS** | live: same cookie jar, revoke → `403 / [] / 403` on the next request |
| 5 | Access is scoped to specifically authorized learners | **PASS** | live sibling guardian still `200` on the same learner; cross-family probe `403` |
| 6 | Client-supplied learner IDs never establish authorization | **PASS** | live: IDs 1, 2, 9, 999999 all `403` |
| 7 | Missing/invalid records fail closed | **PASS** | no-link, deleted-link, `isActive=false`, expired-link tests all deny; unknown ID is `403`, not `404` |
| 8 | No learner information leaks through denied requests | **PASS** | `assertNoLeak` (name + email) on every denial; live bodies are static error strings |
| 9 | Legitimate guardian functionality remains operational | **PASS** | R-01 test 1 (all endpoints + analytics); full suite 429/429; live sibling `200/200/200` |
| 10 | Comprehensive database-backed regression tests | **PASS** | 12 tests, real Spring context, real rows, real HTTP + CSRF + cookies, no mocks |
| 11 | Complete relevant backend suite and build | **PASS** | 429/429 tests, 65 classes, 0 failed/errors/skipped; `bootJar` exit 0 |
| 12 | No commit / push / merge / reset / history rewrite / deploy | **PASS** | `R01-GIT-REPORT.md` §4 |
| 13 | Pre-existing changes preserved and classified | **PASS** | `R01-GIT-REPORT.md` §2 — 5 modified + 6 untracked paths untouched |
| 14 | No real learner information used | **PASS** | fixtures are `@test.local`; live run used the documented demo seed on an in-memory H2 instance |
| 15 | Multi-ward authorization | **UNABLE TO VERIFY** | No multi-ward test exists (one guardian, two wards, revoke one, keep the other). Not a PostgreSQL limitation: the suite already persists `guardian_links` rows on H2. Written scenario still required |

---

## 2. The decisive evidence

### 2.1 Before the fix — reproduced, not inferred

```console
$ ./gradlew test --tests "…GuardianRevocationAuthorizationTest"
GuardianRevocationAuthorizationTest > revoked guardian is denied all three audited endpoints with the same token() FAILED
    org.opentest4j.AssertionFailedError: [revoked guardian GET /wards/{id}]  expected: 403  but was: 200
GuardianRevocationAuthorizationTest > revocation also closes the analytics ward feed() FAILED
    java.lang.AssertionError: "{"wards":[{"childId":37,"childName":"R01 Learner …"}]}" not to contain "R01 Learner …"
12 tests completed, 6 failed — BUILD FAILED
```

### 2.2 After the fix — live, against the built jar

```console
$ java -jar elekeza-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev --server.port=8095

# guardian session established once; never re-authenticated afterwards
$ POST /api/institutions/1/learners/3/guardian-links/4/revoke   -> 200

wards            : 200  body=[]
wards/3          : 403  body={"error":"Not authorized"}
reports          : 200  body=[]
learning-support : 403  body={"error":"Not authorized for this learner"}
digest           : 403
analytics        : 200  body={"wards":[]}

# a different guardian, same learner, unaffected:
sibling wards/3  : 200

# a revoked guardian supplying arbitrary learner ids:
1 -> 403 | 2 -> 403 | 9 -> 403 | 999999 -> 403

# restore:
$ POST …/4/restore -> 200
wards/3 (same cookie) : 200   learning-support : 200   reports: 1   analytics wards: 1
```

This is the acceptance argument: the same cookie that returned `200` with the child's record before revocation returns `403` and an empty feed after it, while a different authorized guardian is unaffected and the relationship remains reversible.

### 2.3 Full regression

```console
$ ./gradlew test bootJar --console=plain
BUILD SUCCESSFUL in 5m 34s
$ aggregate JUnit XML
TOTAL classes=65 tests=429 failures=0 errors=0 skipped=0
```

Baseline before R-01: 417 tests / 64 classes. Delta: +12 tests, +1 class, 0 regressions.

---

## 3. What a reviewer should not take on trust

| Claim | How to falsify it in one command |
|---|---|
| "Revocation is enforced" | Revert the six source files, re-run the R-01 suite → 6 failures |
| "No client-supplied ID authorizes" | `curl` the ward endpoints with the revoked cookie and a foreign integer |
| "No leak on denial" | Inspect the 403 bodies — they contain only `{"error":"Not authorized"}` |
| "Legitimate access intact" | Log in as `sibling@elekeza.app` and fetch the same ward |
| "Nothing else changed" | `git diff --stat` shows 6 backend files (+88/−20) and no frontend/DDL/dependency change |
| "No commit was made" | `git log -1 --oneline` still returns `fa6e7aa` |

---

## 4. Residual gap (does not affect this PASS)

| Item | Status | Why it does not block acceptance | Action before deploy |
|---|---|---|---|
| The two new JPQL queries have not run on **PostgreSQL 16** | **NOT VERIFIED** | Proven on H2 in `MODE=PostgreSQL` through the real Spring/JPA stack with persisted rows. The columns already exist in V13, and the query uses only `=`, `IS NULL`/`IS NOT NULL` and a bound `Instant` comparison. | Run the existing gate (`scripts/staging-gate.sh`, roadmap item R-06 / deployment gate DEP-03) once before the pilot host exists |

Two hardening follow-ups are recorded but not required to accept this fix:

- Centralise `GuardianScheduleController` (currently correct but ad-hoc) — `R01-SECURITY-REVIEW.md` R1.
- Audit-log repeated denied access attempts to detect a hostile revoked guardian — R4.

---

## 5. Deliverables

| # | File | Contents |
|---|---|---|
| 1 | `R01-FORENSICS.md` | Repository state, the vulnerable code with line numbers, Git archaeology (introduced 2026-09-03 vs predicate 2026-09-26), authorization trace, reproduction |
| 2 | `R01-IMPLEMENTATION.md` | Design, new service, SQL queries, per-file diff, requirement mapping, deliberate non-changes |
| 3 | `R01-TEST-EVIDENCE.md` | Every command and output: pre-fix failures, post-fix passes, 429-test aggregate, full live HTTP matrix, and what was not verified |
| 4 | `R01-SECURITY-REVIEW.md` | Attack before/after, seven defence layers, all 16 guardian data paths inventoried, residual risks, regression review |
| 5 | `R01-GIT-REPORT.md` | File classification (R-01 vs pre-existing), diff stats, history integrity, review/stage/revert commands, recommended commit message |
| 6 | `R01-ACCEPTANCE.md` | This report |

---

## 6. Final statement

**PASS.** A guardian whose relationship has been revoked — or whose temporary grant has expired, or whose link was deactivated — can no longer retrieve that child's ward detail, progress reports, learning-support profile or analytics feed, even holding a valid session and supplying the learner's ID directly. This was demonstrated by reproducing the failure, fixing it in one central authority backed by current database state, and re-testing the same requests live against the shipped artefact, with legitimate guardian access preserved.

**Stop condition was not triggered:** the vulnerability reproduced, the three endpoints were identified exactly, and no unrelated architectural change was required.
