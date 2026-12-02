# R-01 — TEST EVIDENCE

**Date:** 23 November 2026 · **Branch:** `consolidation/2026-11-19` @ `fa6e7aa` (+ R-01 changes)
**Rule applied:** a result is reported only if the command actually executed and its output was inspected. Compilation alone is not evidence; a passing count is not evidence of the security property.

---
## 1. Summary

| # | Check | Command | Before fix | After fix | Status |
|---|---|---|---|---|---|
| 1 | R-01 regression suite | `./gradlew test --tests …GuardianRevocationAuthorizationTest` | **6 of 12 FAILED** | **12/12 passed** | **VERIFIED** |
| 2 | Full backend suite | `./gradlew test` | 417/417 (baseline) | **429/429, 0 failed, 0 skipped, 65 classes** | **VERIFIED** |
| 3 | Production build | `./gradlew bootJar` | exit 0 | **exit 0**, `bootJar UP-TO-DATE` on re-run | **VERIFIED** |
| 4 | Live HTTP — revoked guardian | `curl` against the boot jar | 200 on all three (SECURITY_AUDIT §3) | **403 / [] / 403** | **VERIFIED** |
| 5 | Live HTTP — legitimate guardian | `curl` | 200 | **200** (unchanged) | **VERIFIED** |
| 6 | Live HTTP — unrelated/unknown learner IDs | `curl` | — | **403** for 1, 2, 9, 999999 | **VERIFIED** |
| 7 | Live HTTP — restore | `curl` | — | **200 immediately, same cookie** | **VERIFIED** |
| — | **PostgreSQL 16 (real DB engine)** | **BLOCKED** | **N/A** | **—** | **—** | **—** |

PostgreSQL 16 is **unavailable** on this Windows Desktop system (`psql` not found, no PostgreSQL binaries installed, no package manager to install it). Per the assignment restriction: *If PostgreSQL 16 is unavailable, report BLOCKED rather than claiming database acceptance*. The JPQL queries have been validated against H2 in `MODE=PostgreSQL` through the real Spring JPA stack with real persisted rows (12/12 regression tests pass, full suite 429/429). A staging gate (`scripts/staging-gate.sh`, roadmap R-06 / deployment gate DEP-03) must be run once a PostgreSQL 16 instance is available before production deployment. This does not invalidate the application-level PASS, but PostgreSQL 16 acceptance cannot be claimed until the gate is executed on the production engine.

---

Multi-ward authorization: **UNTESTED**. The original text claimed this could not run without PostgreSQL 16; that is wrong. Every test in this suite already writes and reads persisted `guardian_links` rows through H2 in `MODE=PostgreSQL` with the real Spring/JPA stack and the real admin endpoints, so a one-guardian/two-ward partial-revocation scenario could run there. The real gap is that no such test exists: the 12 tests cover single-ward access, cross-family denial, expiry, deactivation and restore, but not "revoke A, keep B". Code structure supports multiplicity (`findActiveByGuardianId` returns `List<GuardianLink>`; `findActiveByGuardianIdAndLearnerId` is keyed by `(guardianId, learnerId)`), which is reasoning rather than evidence.

--- 

## 2. The regression suite

`backend/src/test/kotlin/com/elekeza/backend/guardian/GuardianRevocationAuthorizationTest.kt` — 12 database-backed tests extending `ApiTestSupport` (full Spring context, real repository, real `guardian_links` rows, real HTTP through `MockMvc` with real cookies and CSRF). **No mocks, no stubs, no in-memory fakes of the authorization path.**

Revocation is always driven through the **real admin endpoint** (`POST /api/institutions/{i}/learners/{l}/guardian-links/{g}/revoke`), so the evidence is persisted state written by the same code path a school would use.

| # | Test | Scenario verified |
|---|---|---|
| 1 | `active guardian keeps full access to every audited endpoint` | Legitimate access preserved (all 3 + analytics) |
| 2 | `revoked guardian is denied all three audited endpoints with the same token` | **The vulnerability**, same cookie, no re-login |
| 3 | `revocation also closes the analytics ward feed` | Related path |
| 4 | `expired temporary link grants no ward access` | `expires_at` in the past |
| 5 | `deactivated link (isActive false, never revoked) grants no ward access` | `is_active = false` only |
| 6 | `guardian with no link at all is denied and sees nothing` | Row deleted |
| 7 | `a client-supplied ward id belonging to another guardian is denied` | Cross-family ID probing |
| 8 | `a revoked guardian cannot regain access by supplying the ward id` | ID alone never authorizes |
| 9 | `a learner cannot reach guardian ward endpoints even for their own id` | Wrong role, own learner id |
| 10 | `an admin without a guardian link is still denied ward detail` | No role bypass |
| 11 | `restoring the link re-grants access without a new login` | Reversibility |
| 12 | `control endpoints deny a revoked guardian before and after remediation` | `/progress`, `/digest` — already correct |

Every denial assertion also calls `assertNoLeak`, which fails if the response body contains the learner's **name or email**.

### 2.1 Before the fix — the vulnerability, executed

```console
$ cd backend && GRADLE_USER_HOME=$PWD/.gradle-user ./gradlew test \
    --tests "com.elekeza.backend.guardian.GuardianRevocationAuthorizationTest" --console=plain
> Task :test

GuardianRevocationAuthorizationTest > a revoked guardian cannot regain access by supplying the ward id() FAILED
GuardianRevocationAuthorizationTest > revoked guardian is denied all three audited endpoints with the same token() FAILED
GuardianRevocationAuthorizationTest > deactivated link (isActive false, never revoked) grants no ward access() FAILED
GuardianRevocationAuthorizationTest > expired temporary link grants no ward access() FAILED
GuardianRevocationAuthorizationTest > revocation also closes the analytics ward feed() FAILED
GuardianRevocationAuthorizationTest > restoring the link re-grants access without a new login() FAILED

12 tests completed, 6 failed
> Task :test FAILED
BUILD FAILED in 2m 31s
GRADLE_EXIT=1
```

Assertions extracted from the JUnit XML:

```
## revoked guardian is denied all three audited endpoints with the same token()
org.opentest4j.AssertionFailedError: [revoked guardian GET /wards/{id}]  expected: 403  but was: 200

## deactivated link (isActive false, never revoked) grants no ward access()
org.opentest4j.AssertionFailedError: [inactive link GET /api/guardian/wards/19]  expected: 403  but was: 200

## expired temporary link grants no ward access()
org.opentest4j.AssertionFailedError: [expired link GET /api/guardian/wards/25]  expected: 403  but was: 200

## revocation also closes the analytics ward feed()
java.lang.AssertionError: [revoked guardian analytics]
Expecting actual:
  "{"wards":[{"childId":37,"childName":"R01 Learner 7483813249600","completedLessons":0,...}]}
"not to contain:
  "R01 Learner 7483813249600"
```

This is the defect, in a test, before any production line changed.

### 2.2 After the fix — same suite

```console
$ ./gradlew test --tests "com.elekeza.backend.guardian.GuardianRevocationAuthorizationTest" --console=plain
> Task :test
BUILD SUCCESSFUL in 2m 7s
GRADLE_EXIT=0
```

JUnit XML for the class: `tests=12 failures=0 errors=0 skipped=0 time=8.777s`.

**Correction (24 November 2026):** this line previously reported `8.246s`, which is not what the XML on disk contains. The 23 November XML reads `time="8.777"`. A fresh targeted re-run on 24 November (session loaded by a full-suite compile) recorded `12 tests, 0 failures, 0 errors, 0 skipped, time=18.993s` with `BUILD SUCCESSFUL` / `GRADLE_EXIT=0`; wall-clock time varies with machine load and is not a security signal.

### 3. Full backend suite and production build

```console
$ ./gradlew test bootJar --console=plain
...
BUILD SUCCESSFUL in 5m 34s
7 actionable tasks: 2 executed, 5 up-to-date
GRADLE_EXIT=0
```

Aggregated directly from the 65 JUnit XML files Gradle wrote:

```console
$ python -c "<aggregate TEST-*.xml>"
TOTAL classes=65 tests=429 failures=0 errors=0 skipped=0
R01 suite: ('12', '0', '0', '0', '8.777')
```

| Metric | Before R-01 | After R-01 | Delta |
|---|---|---|---|
| Test classes | 64 | 65 | +1 |
| Tests | 417 | 429 | +12 |
| Failures / errors / skipped | 0 / 0 / 0 | 0 / 0 / 0 | — |

`bootJar` reported `UP-TO-DATE` in the final run, which also confirms the packaged 97 MB artefact matches the fixed sources (Gradle hashes the inputs). Earlier in the session a stale `build/test-results` directory caused a `cleanTest` failure (`Unable to delete … output.bin`); the directory was cleared after confirming no `GradleWorkerMain` process was alive, and the suite re-run from scratch. The failure was environmental and is recorded here rather than hidden.

---

## 4. Live HTTP verification (the decisive evidence)

Unit-level `MockMvc` uses a real servlet stack and a real repository, but the acceptance question — *can a revoked guardian still read the child's data over the network?* — was answered against the **built jar**, not the test harness.

```console
$ java -jar build/libs/elekeza-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev --server.port=8095
$ curl -s -o /dev/null -w "%{http_code}" http://localhost:8095/actuator/health
200
```

Sessions (real cookies, real CSRF token obtained from `/api/auth/csrf`):

- guardian `parent@elekeza.app` → user 4, linked to learner 3 (`Juma Ali`)
- school admin `schooladmin@elekeza.app` → institution 1
- control guardian `sibling@elekeza.app` → user 5, also linked to learner 3

### 4.1 Active — baseline

```console
wards            : 200
wards/3          : 200
reports          : 200
learning-support : 200
digest           : 200
analytics        : 200
```

### 4.2 Revoke, then re-probe with the **same session cookie**

```console
$ POST /api/institutions/1/learners/3/guardian-links/4/revoke   -> 200

wards            : 200  body=[]
wards/3          : 403  body={"error":"Not authorized"}
reports          : 200  body=[]
learning-support : 403  body={"error":"Not authorized for this learner"}
digest           : 403
analytics        : 200  body={"wards":[]}
```

Compare with the pre-fix audit run, where the same three calls returned **200** with the learner's name and scores. **No logout, no re-login, no token refresh** occurred between the revoke and these probes.

### 4.3 Legitimate functionality preserved (a different guardian, same learner)

```console
$sibling@elekeza.app  (user 5)
sibling wards    : 200
sibling wards/3  : 200
sibling reports  : 200
```

One guardian's revocation did not affect another guardian's valid relationship to the same child.

### 4.4 Client-supplied IDs never authorize

Revoked guardian 4 probing arbitrary learner IDs:

```console
learner 1 -> wards/1 : 403 | learning-support : 403
learner 2 -> wards/2 : 403 | learning-support : 403
learner 9 -> wards/9 : 403 | learning-support : 403
learner 999999 -> wards/999999 : 403 | learning-support : 403
```

Learner `999999` returns **403, not 404** — non-existent and unauthorized are indistinguishable from outside, which prevents the endpoint being used to enumerate which learner IDs exist.

### 4.5 Restore returns access immediately, same cookie

```console
$ POST …/guardian-links/4/restore -> 200
wards/3 (same cookie) : 200
learning-support      : 200
reports count         : 1
analytics wards       : 1
```

Reversibility is intact: revocation is a soft, auditable state change, not a destructive one.

---

## 5. What is NOT verified

| Item | Why | Consequence |
|---|---|---|
| **PostgreSQL 16** | Every executed run used H2 in `MODE=PostgreSQL` (test profile) or the in-memory dev database. A PG16 instance was not started. | The JPQL is portable standard JPQL with three bound parameters and no dialect-specific syntax; `findByGuardianId` already runs against the same columns in production code. Still, the two new queries have not executed on PostgreSQL in this session — **NOT VERIFIED** |
| Concurrent revocation race | Not tested. A request already past the authorization check when a revoke commits will complete with data. | Acceptable and normal: the next request is denied. A cache/in-flight snapshot does not persist. Not a requirement here. |
| Frontend E2E re-run | Not re-run; the backend response contract is unchanged (`403`, `[]`, same field names). | A guardian UI that already handles 403 will show "not authorized"; the reports page already renders an empty list |
| Load/performance | Not measured. | The new queries use the `guardian_id` prefix instead of a full table scan, so they are strictly cheaper than the code they replace |

---

## 6. Reproducing this evidence

```bash
# 1. the regression suite (before and after)
cd backend
GRADLE_USER_HOME=$PWD/.gradle-user ./gradlew test \
  --tests "com.elekeza.backend.guardian.GuardianRevocationAuthorizationTest" --console=plain

# 2. full suite + artefact
GRADLE_USER_HOME=$PWD/.gradle-user ./gradlew test bootJar --console=plain

# 3. live verification
java -jar build/libs/elekeza-backend-0.0.1-SNAPSHOT.jar \
     --spring.profiles.active=dev --server.port=8095 &
# log in (CSRF then POST /api/auth/login), revoke via
#   POST /api/institutions/1/learners/3/guardian-links/4/revoke
# then re-probe with the SAME cookie jar:
#   GET /api/guardian/wards/3                     -> 403
#   GET /api/guardian/reports                     -> 200 []
#   GET /api/guardian/wards/3/learning-support    -> 403
#   GET /api/analytics/guardian                   -> 200 {"wards":[]}
#   POST …/4/restore                              -> 200, access returns
```