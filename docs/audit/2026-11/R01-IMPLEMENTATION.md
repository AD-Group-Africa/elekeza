# R-01 — IMPLEMENTATION

**Remediation:** SEC-01 guardian revocation authorization defect
**Date:** 23 November 2026
**Change set:** 6 files modified, 2 files added, 0 files deleted, 0 migrations, 0 dependencies

---

## 1. Design

The defect was not "a missing `if`" in three places; it was that **authorization was expressed ad hoc in every caller**. Each endpoint re-implemented "is this guardian linked to this learner?" as a lambda over `findAll()`, so a lifecycle rule added later could be — and was — applied inconsistently.

The fix introduces **one authority** and routes every guardian-scoped read through it:

```
Controller / Service
   └─ GuardianAccessService        ← the only place that decides "may this adult see this learner?"
        └─ GuardianLinkRepository  ← lifecycle predicate evaluated in SQL
             └─ guardian_links     ← is_active, revoked_at, expires_at (current persisted state)
```

Three properties make the failure mode closed:

1. **Persisted, not asserted.** The decision is a SQL predicate over the row's current columns. No caching, no JWT claim, no in-memory flag. A `UPDATE guardian_links SET revoked_at = now()` committed by a school is visible to the very next request.
2. **Redundant in-memory re-check.** `GuardianLink.currentlyActive()` is re-applied to whatever the query returned. If a future edit drifts the JPQL from the canonical predicate, the second gate still denies.
3. **Absence is denial.** `activeLink()` returns `null`; `requireActiveLink()` throws `403`. No caller can accidentally treat "no link" as "look up the learner anyway", because the only way to obtain learner data is through the returned `GuardianLink`.

---

## 2. New file — `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianAccessService.kt`

```kotlin
@Service
@Transactional(readOnly = true)
class GuardianAccessService(
    private val guardianLinkRepo: GuardianLinkRepository,
) {
    fun activeLinks(guardian: User, now: Instant = Instant.now()): List<GuardianLink> =
        guardianLinkRepo.findActiveByGuardianId(guardian.id, now)
            .filter { it.currentlyActive(now) }

    fun activeWardIds(guardian: User, now: Instant = Instant.now()): Set<Long> =
        activeLinks(guardian, now).map { it.learnerId }.toSet()

    fun activeLink(guardian: User, learnerId: Long, now: Instant = Instant.now()): GuardianLink? =
        guardianLinkRepo.findActiveByGuardianIdAndLearnerId(guardian.id, learnerId, now)
            .firstOrNull { it.currentlyActive(now) }

    fun requireActiveLink(guardian: User, learnerId: Long): GuardianLink =
        activeLink(guardian, learnerId)
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized for this learner")

    fun isActiveGuardianOf(guardian: User, learnerId: Long): Boolean =
        activeLink(guardian, learnerId) != null
}
```

`@Transactional(readOnly = true)` keeps the check in the caller's transaction/connection pool without write overhead.

---

## 3. Repository — lifecycle in SQL

`GuardianLinkRepository.kt` gained two queries. Both encode the canonical predicate (`is_active = true AND revoked_at IS NULL AND (expires_at IS NULL OR expires_at > now)`), and both bind `now` as a parameter so expiry is evaluated server-side rather than by a client clock:

```kotlin
@Query("""
    SELECT l FROM GuardianLink l
    WHERE l.guardianId = :guardianId
      AND l.isActive = true
      AND l.revokedAt IS NULL
      AND (l.expiresAt IS NULL OR l.expiresAt > :now)
""")
fun findActiveByGuardianId(guardianId: Long, now: Instant): List<GuardianLink>

@Query("""
    SELECT l FROM GuardianLink l
    WHERE l.guardianId = :guardianId
      AND l.learnerId = :learnerId
      AND l.isActive = true
      AND l.revokedAt IS NULL
      AND (l.expiresAt IS NULL OR l.expiresAt > :now)
""")
fun findActiveByGuardianIdAndLearnerId(
    guardianId: Long, learnerId: Long, now: Instant,
): List<GuardianLink>
```

Both are indexed-prefix lookups on `guardian_id` rather than full table scans. **No schema change was required**: `is_active`, `revoked_at` and `expires_at` already exist (V13), so this is a read-path correction, not a migration. Flyway is untouched.

---

## 4. Call-site changes

### 4.1 `GuardianWardDetailController.kt` — `GET /api/guardian/wards/{id}`

```diff
-        // A guardian may only view their own linked ward.
-        val link = guardianLinkRepo.findAll().firstOrNull { it.guardianId == guardian.id && it.learnerId == id }
-            ?: return ResponseEntity.status(403).body(mapOf("error" to "Not authorized"))
+        // R-01: a guardian may only view a ward they are linked to *now*. The
+        // authorization decision comes from persisted lifecycle state, never from
+        // the (guardianId, learnerId) pair alone and never from the JWT.
+        val link = guardianAccess.activeLink(guardian, id)
+            ?: return ResponseEntity.status(403).body(mapOf("error" to "Not authorized"))
```

The response body on denial is unchanged (`{"error":"Not authorized"}`), so the frontend contract and the non-disclosure behaviour are preserved. The `GuardianLinkRepository` constructor dependency was replaced by `GuardianAccessService`.

### 4.2 `GuardianReportsController.kt` — `GET /api/guardian/reports`

```diff
-        val links = guardianLinkRepo.findAll().filter { it.guardianId == guardian.id }
+        // R-01: only currently-active links produce reports, so a revoked or
+        // expired relationship disappears from this feed immediately.
+        val links = guardianAccess.activeLinks(guardian)
```

Revoked links now simply produce no report row. The endpoint still returns `200 []` — the shape the reports page already handles — so this is a data correction, not an error-state change.

### 4.3 `PersonalizationService.kt` — `GET /api/guardian/wards/{wardId}/learning-support`

```diff
-        val link = guardianLinkRepo.findAll().firstOrNull { it.guardianId == guardian.id && it.learnerId == wardId }
-            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Not authorized")
+        // R-01: fail closed on persisted relationship state (403 when the link is
+        // revoked, deactivated or expired) before any ward data is read.
+        guardianAccess.requireActiveLink(guardian, wardId)
```

The check now happens **before** the learner, profile and signal reads — no ward data is touched on a denied request.

### 4.4 `AnalyticsController.kt` — `GET /api/analytics/guardian` (related path)

```diff
-        val linkedLearnerIds = guardianLinkRepo.findByGuardianId(guardian.id).map { it.learnerId }.toSet()
+        val linkedLearnerIds = guardianAccess.activeWardIds(guardian)
```

### 4.5 `TeacherController.kt` — `POST /api/teacher/guardian-link` (related path)

```diff
-        val exists = guardianLinkRepo.findAll().any { it.guardianId == guardian.id && it.learnerId == student.id }
+        val exists = guardianAccess.isActiveGuardianOf(guardian, student.id)
```

**This is the one intentional behaviour change** and it is required for correctness: previously the existence of *any* row — including a revoked one — suppressed re-linking, so a school that revoked a guardian could never re-establish the relationship through this endpoint. Now only a **currently active** link suppresses the insert, so revocation remains reversible while a revoked row authorizes nothing.

---

## 5. Requirement-by-requirement mapping

| Non-negotiable requirement | How it is met |
|---|---|
| Authorization reflects current persisted permissions | SQL predicate over `is_active`/`revoked_at`/`expires_at` on every request; no caching layer |
| Revoked relationships must not grant access | All five call sites route through `GuardianAccessService`; verified live (`R01-TEST-EVIDENCE.md` §4) |
| Access scoped to specifically authorized learners | `activeLink`/`requireActiveLink` are keyed by `(guardianId, learnerId)`; `activeWardIds` scopes feeds |
| Client-supplied learner IDs never establish authorization | The path variable is only *compared* against the caller's own persisted links; it never selects a learner directly. Probing `1`, `2`, `9`, `999999` returns 403 |
| Missing/invalid records fail closed | `null` → `ResponseStatusException(FORBIDDEN)`; empty list → empty feed; no fallback branch exists |
| No learner information leaks through denied requests | Denial bodies are static strings; asserted per endpoint by `assertNoLeak` (name + email) |
| Existing legitimate functionality remains operational | 12/12 R-01 tests green incl. active-guardian access; full suite 429/429; live check confirms a second, unrelated guardian retains access |

---

## 6. Deliberately not changed

| Item | Reason |
|---|---|
| `GuardianScheduleController.kt:39` | Already lifecycle-correct (`filter { … && it.currentlyActive() }`). Centralising it would be churn with no security effect; noted as follow-up, not fixed. |
| `AnalyticsController.kt:232` (`guardianLinkRepo.findAll()` in the admin dashboard guardian *count*) | An aggregate metric for admins, not a guardian data path. Uses bare `isActive`; changes no access decision. Left as-is to avoid unrelated behaviour change. |
| `ShowcaseDataInitializer` `findAll()` uses | Dev seed only, no authorization semantics. |
| `GuardianLink.currentlyActive()` implementation | Correct and already used by 12 call sites; reused rather than redefined. |
| Database schema / migrations | No change needed — the columns already exist (V13). |
| JWT / session / cookie handling | Irrelevant to the defect (see `R01-FORENSICS.md` §5); changing it would have been a red herring. |
| Frontend | Response shapes and status codes on the allowed path are unchanged; 403 and `[]` were already handled. |

---

## 7. Files changed

| # | File | Type | Lines |
|---|---|---|---|
| 1 | `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianAccessService.kt` | **new** | 65 lines |
| 2 | `backend/src/test/kotlin/com/elekeza/backend/guardian/GuardianRevocationAuthorizationTest.kt` | **new** | 293 lines, 12 `@Test` |
| 3 | `backend/src/main/kotlin/com/elekeza/backend/institution/GuardianLinkRepository.kt` | modified | +33/−0 |
| 4 | `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianWardDetailController.kt` | modified | +5/−4 |
| 5 | `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianReportsController.kt` | modified | +4/−3 |
| 6 | `backend/src/main/kotlin/com/elekeza/backend/personalization/PersonalizationService.kt` | modified | +5/−4 |
| 7 | `backend/src/main/kotlin/com/elekeza/backend/analytics/AnalyticsController.kt` | modified | +7/−4 |
| 8 | `backend/src/main/kotlin/com/elekeza/backend/teacher/TeacherController.kt` | modified | +6/−1 |

Net production diff: **+60 / −16** across the six production files, plus one new service and one new test class. No dependency, migration, configuration or frontend change.

**Correction (24 November 2026):** this table previously claimed +62/+330 lines and a +88/−20 production diff, and an earlier draft of `R01-GIT-REPORT.md` recorded 63/20. None of those figures matched the working tree. The values above were re-measured with `git diff --numstat` and `wc -l`; the test class contains exactly 12 `@Test` methods.

---

## 8. Build and correctness notes

- Compilation is clean; the only warnings are two pre-existing ones in `AnalyticsController.kt:246` (`updatedAt != null` always true, Elvis on a non-nullable `Instant`) and one pre-existing unused variable in `ContentAdaptationService.kt:129`. A warning introduced by the first draft (`Variable 'link' is never used` in `PersonalizationService`) was removed before the final run.
- `bootJar` was `UP-TO-DATE` in the final verification run, confirming the packaged artefact matches the fixed sources.
- The fix is purely additive to the read path: no endpoint URL, request body, response field or status code changed for an authorized caller.
