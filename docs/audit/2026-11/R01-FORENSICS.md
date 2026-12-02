# R-01 — FORENSICS

**Remediation:** SEC-01 guardian revocation authorization defect
**Date:** 23 November 2026
**Worktree:** `C:\Users\thrillerpark\Desktop\Flagship Projects\Elekeza`
**Branch / HEAD at start:** `consolidation/2026-11-19` @ `fa6e7aa` (up to date with `origin/consolidation/2026-11-19`)
**Mode:** read-only forensics; no branch, commit, reset or remote operation performed.

---

## 1. Executive finding

**The vulnerability is real and was reproduced against unmodified code before any fix was written.**

Three endpoints authorized a guardian by matching only `(guardianId, learnerId)` on a table scan of `guardian_links`. They never consulted `is_active`, `revoked_at` or `expires_at`. A school that revoked a guardian therefore removed the child from the guardian's **ward list** while `/wards/{id}`, `/reports` and `/wards/{id}/learning-support` kept serving the child's name, SNE classification, scores and progress — using the very same session cookie.

A fourth related path (`/api/analytics/guardian`) had the same class of defect with a narrower cause: it filtered by `guardianId` only, ignoring lifecycle state entirely.

**Root cause is historical, not a typo.** Git archaeology (§4) shows the vulnerable lookups date from **2026-09-03**, while the lifecycle predicate `GuardianLink.currentlyActive()` was introduced three weeks later on **2026-09-26**. Every consumer written or touched after that date uses the predicate; the three controllers that predate it were never retrofitted. The `GuardianLinkLifecycleController` docstring then asserted that "every check now consults `currentlyActive`", which was true for the files that were touched and false for the ones that were not.

---

## 2. Repository state at start

```console
$ git status --porcelain
 M backend/.dockerignore
 M backend/Dockerfile
 M frontend/src/config/navigation.ts
 M frontend/src/config/routes.ts
 M frontend/src/features/auth/screens/LoginScreen.tsx
?? ELEKEZA_DEPLOYMENT_READINESS.md  … (7 audit reports)
?? Make-ClaudeAuditZip.ps1
?? Push-Sprint2.ps1
?? docs/reports/
?? frontend/src/app/(app)/privacy/
?? frontend/src/features/privacy/
?? ignal.
$ git rev-parse --abbrev-ref HEAD   → consolidation/2026-11-19
$ git log -1 --oneline              → fa6e7aa Activate the school-admin role …
```

Five pre-existing modifications and six pre-existing untracked paths were present **before** R-01 began. They are unrelated to this remediation (a Dockerfile wrapper change and an uncommitted privacy UI) and were left untouched. Classification is in `R01-GIT-REPORT.md` §2.

---

## 3. The vulnerable code

### 3.1 `GET /api/guardian/wards/{id}` — `GuardianWardDetailController.kt:26`

```kotlin
val link = guardianLinkRepo.findAll().firstOrNull { it.guardianId == guardian.id && it.learnerId == id }
    ?: return ResponseEntity.status(403).body(mapOf("error" to "Not authorized"))
```

Two IDs matched, no lifecycle predicate. Returns name, relationship, `sneType`, `lessonsCompleted`, `averageScore`, `recentQuizzes`, `progressHistory`.

### 3.2 `GET /api/guardian/reports` — `GuardianReportsController.kt:28`

```kotlin
val links = guardianLinkRepo.findAll().filter { it.guardianId == guardian.id }
```

Filters by guardian only. Every historical link — revoked, deactivated or expired — produces a report row containing the child's name, completion counts and average score.

### 3.3 `GET /api/guardian/wards/{wardId}/learning-support` — `PersonalizationService.kt:235`

```kotlin
val link = guardianLinkRepo.findAll().firstOrNull { it.guardianId == guardian.id && it.learnerId == wardId }
    ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized")
```

Exposed by `PersonalizationControllers.kt:113` (`GuardianLearningSupportController`). Returns the child's presentation preferences, inferred learning signals and a narrative summary.

### 3.4 Related path — `GET /api/analytics/guardian`

```kotlin
val linkedLearnerIds = guardianLinkRepo.findByGuardianId(guardian.id).map { it.learnerId }.toSet()
```

Lifecycle-blind: an indexed query, but still lifecycle-blind. A revoked guardian receives each child's `childName`, completed/pending lesson counts, average score and a full progress timeline.

### 3.5 Control paths that were already correct (and prove the intent)

| Endpoint | File | Guard |
|---|---|---|
| `GET /api/guardian/wards` | `GuardianController.kt:25` | `filter { it.currentlyActive() }` |
| `GET /api/guardian/wards/{id}/progress` | `GuardianController.kt:66` | `it.currentlyActive()` |
| `GET /api/guardian/wards/{id}/digest` | `GuardianDigestController.kt:60` | `it.currentlyActive()` |
| `GET /api/guardian/schedule` | `GuardianScheduleController.kt:39` | `it.currentlyActive()` |
| Finance / attendance / assignments / exams / messaging / consent / deadline / accessibility | 12 call sites | `currentlyActive()` |

Revocation was therefore enforced **inconsistently**: the child disappeared from the list and from finance, but remained readable through the detail, report and support endpoints.

---

## 4. Git archaeology — why the flaw existed

```console
$ git log -S "it.guardianId == guardian.id && it.learnerId == id" \
    -- backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianWardDetailController.kt
1aa51b9 2026-09-03 Release v0.1.0 - Major update with new features

$ git log -S "fun currentlyActive" -- backend/src/main/kotlin/com/elekeza/backend/institution/GuardianLink.kt
f735e2d 2026-09-26 checkpoint: preserve Elekeza reconciliation work before staging AI integration

$ git log --diff-filter=A -- backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianReportsController.kt
e702b17 2026-07-23 feat: production-ready Elekeza – all workflows, AI, SMS, M-Pesa, admin, …
```

**Timeline:**

1. **2026-07-23** — `GuardianReportsController` created. Guardian access was identity-based: a link row meant access, full stop.
2. **2026-09-03** — `GuardianWardDetailController` created with the same identity-based lookup.
3. **2026-09-26** — the school-revocation feature introduces `is_active`, `revoked_at`, `expires_at` and `GuardianLink.currentlyActive()`. Wards list, finance, attendance, digest, exams, messaging are retrofitted.
4. **The three identity-based lookups were never retrofitted.** No test covered them, so nothing failed.

This is the archetypal retrofit gap: a security predicate added later, applied to the files the author was working on, with no compilation or test signal for the ones they were not. It is not a moment of carelessness; it is what happens when authorization is expressed as an ad-hoc lambda in each caller instead of one authority.

---

## 5. Authorization trace (before the fix)

```
HTTP GET /api/guardian/wards/3
  → SecurityConfig: /api/guardian/** hasAnyRole(GUARDIAN, SCHOOL_ADMIN, ADMIN)
       └─ JwtAuthFilter: access JWT valid for 15 min → principal(User) from cookie
          └─ NOTE: the JWT carries id/email/type only. It contains no relationship
             state, so it cannot express "revoked" and never had to: the database
             was always available. The flaw was that the database was queried
             without its lifecycle columns.
  → GuardianWardDetailController.getWardDetail(guardian, id=3)
       └─ guardianLinkRepo.findAll()                     ← full table read
            .firstOrNull { guardianId == 4 && learnerId == 3 }
            └─ matches row id=1 even when revoked_at IS NOT NULL
  → userRepo.findById(3), learnerProfileRepo, lessonProgressRepo
  → 200 with name, sneType, scores, history
```

Same shape for `/reports` (row per link) and `/learning-support` (row → `requireActiveLink` did not exist; the controller threw `FORBIDDEN` only when **no** row existed at all).

**Why logout or JWT renewal was irrelevant:** the vulnerability was never in the token. Each request re-read the table, so the *only* thing missing was the lifecycle predicate in the query. That is also why the fix needs no token change: put the predicate in the read and the next request — with the same cookie — is denied.

---

## 6. Reproduction against unmodified code

A regression suite was written **first** and executed against the untouched production code.

```console
$ ./gradlew test --tests "com.elekeza.backend.guardian.GuardianRevocationAuthorizationTest"
GuardianRevocationAuthorizationTest > a revoked guardian cannot regain access by supplying the ward id() FAILED
GuardianRevocationAuthorizationTest > revoked guardian is denied all three audited endpoints with the same token() FAILED
GuardianRevocationAuthorizationTest > deactivated link (isActive false, never revoked) grants no ward access() FAILED
GuardianRevocationAuthorizationTest > expired temporary link grants no ward access() FAILED
GuardianRevocationAuthorizationTest > revocation also closes the analytics ward feed() FAILED
GuardianRevocationAuthorizationTest > restoring the link re-grants access without a new login() FAILED

12 tests completed, 6 failed
BUILD FAILED
```

Assertion messages from the JUnit XML:

| Test | Assertion |
|---|---|
| revoked guardian denied all three | `[revoked guardian GET /wards/{id}] expected: 403 but was: 200` |
| revoked guardian cannot regain access | `expected: 403 but was: 200` |
| deactivated link | `[inactive link GET /api/guardian/wards/19] expected: 403 but was: 200` |
| expired temporary link | `[expired link GET /api/guardian/wards/25] expected: 403 but was: 200` |
| analytics feed | body contained `{"wards":[{"childId":37,"childName":"R01 Learner …"}]}` — live learner name after revocation |
| restore re-grants | `expected: 403 but was: 200` (the pre-restore assertion) |

The six passing tests at that point were the *controls* (legitimate access, cross-family denial, learner-principal denial, no-link denial, and the two already-correct control endpoints) — which is itself informative: the suite distinguished the broken paths from the correct ones before a line of production code changed.

---

## 7. Scope confirmation (stop-condition check)

| Stop condition | Status |
|---|---|
| Vulnerability reproducible | **Yes** — 6/12 tests failed on unmodified code; live HTTP reproduction also available |
| Three endpoints identifiable | **Yes** — plus one related analytics feed, all named above with line numbers |
| Requires unrelated architectural change | **No** — the fix is one service + two SQL queries + five call sites; no schema change, no migration, no new dependency |

No blocker. Remediation proceeded.

---

## 8. Constraints honoured during forensics

- No commit, push, merge, reset, checkout or history rewrite.
- No file outside the guardian authorization path was modified.
- No real learner data: all fixtures are `@test.local` users created per test run; the live check used the repository's documented demo seed (`parent@elekeza.app`, H2 in-memory, discarded on stop).
- Pre-existing working-tree changes preserved and classified (`R01-GIT-REPORT.md`).
