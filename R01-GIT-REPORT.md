# R-01 — GIT REPORT

**Date:** 23 November 2026
**Branch:** `consolidation/2026-11-19` (unchanged)
**HEAD:** `fa6e7aa` — "Activate the school-admin role and record the full module inventory" (unchanged)
**Upstream:** `origin/consolidation/2026-11-19` at the same commit (unchanged)
**Commits created:** **none**
**Pushes / merges / resets / checkouts / history rewrites:** **none**

---

## 1. What happened to Git during this remediation

Nothing was committed, and no ref was moved. Every change is uncommitted working-tree state, exactly as the operating restrictions require. The repository was on `consolidation/2026-11-19` at the start and is on the same branch at the same commit at the end.

```console
$ git rev-parse --abbrev-ref HEAD   → consolidation/2026-11-19
$ git log -1 --oneline              → fa6e7aa Activate the school-admin role …
$ git status -sb                    → ## consolidation/2026-11-19...origin/consolidation/2026-11-19
```

No `git add`, `git commit`, `git push`, `git merge`, `git reset`, `git checkout`, `git stash`, `git clean`, `git rebase` or `git rm` was executed.

**One non-Git destructive command was run:** `rm -rf backend/build/test-results backend/reports/tests` (build output only, after confirming no test JVM was alive). It deleted regenerated artefacts, not source. Recorded for completeness.

---

## 2. File classification

`git status --porcelain` at the end of the remediation:

| Path | Status | Owner | Category |
|---|---|---|---|
| `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianAccessService.kt` | `??` new | **R-01** | New authorization authority |
| `backend/src/test/kotlin/com/elekeza/backend/guardian/GuardianRevocationAuthorizationTest.kt` | `??` new | **R-01** | New regression suite |
| `backend/src/main/kotlin/com/elekeza/backend/institution/GuardianLinkRepository.kt` | ` M` | **R-01** | Two lifecycle queries added |
| `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianWardDetailController.kt` | ` M` | **R-01** | Vulnerable lookup replaced |
| `backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianReportsController.kt` | ` M` | **R-01** | Vulnerable lookup replaced |
| `backend/src/main/kotlin/com/elekeza/backend/personalization/PersonalizationService.kt` | ` M` | **R-01** | Vulnerable lookup replaced |
| `backend/src/main/kotlin/com/elekeza/backend/analytics/AnalyticsController.kt` | ` M` | **R-01** | Related lifecycle-blind feed fixed |
| `backend/src/main/kotlin/com/elekeza/backend/teacher/TeacherController.kt` | ` M` | **R-01** | Related path made lifecycle-aware |
| `backend/.dockerignore` | ` M` | **pre-existing** | Unrelated (Docker context exclusions) |
| `backend/Dockerfile` | ` M` | **pre-existing** | Unrelated (pinned wrapper build) |
| `frontend/src/config/navigation.ts` | ` M` | **pre-existing** | Unrelated (privacy nav entry) |
| `frontend/src/config/routes.ts` | ` M` | **pre-existing** | Unrelated (privacy route) |
| `frontend/src/features/auth/screens/LoginScreen.tsx` | ` M` | **pre-existing** | Unrelated (not inspected line-by-line; untouched by R-01) |
| `frontend/src/app/(app)/privacy/` | `??` | **pre-existing** | Unrelated privacy UI (untracked) |
| `frontend/src/features/privacy/` | `??` | **pre-existing** | Unrelated privacy UI (untracked) |
| `ELEKEZA_*.md` (7 audit reports) | `??` | **prior session** | Audit deliverables (untracked) |
| `docs/reports/`, `Make-ClaudeAuditZip.ps1`, `Push-Sprint2.ps1`, `ignal.` | `??` | **pre-existing** | Unrelated local artefacts (untracked) |
| `R01-*.md` (6 files, incl. this one) | `??` | **R-01** | Remediation evidence (untracked) |

**Preserved:** all five pre-existing modified files and all six pre-existing untracked paths were left byte-identical. R-01 touched no frontend file and no deployment file.

---

## 3. Diff of the production code

```console
$ git diff --stat -- backend/src
 backend/src/main/kotlin/com/elekeza/backend/analytics/AnalyticsController.kt           | 11 +++++---
 backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianReportsController.kt      |  7 +++--
 backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianWardDetailController.kt   |  9 +++---
 backend/src/main/kotlin/com/elekeza/backend/institution/GuardianLinkRepository.kt      | 33 ++++++++++++++++
 backend/src/main/kotlin/com/elekeza/backend/personalization/PersonalizationService.kt  |  9 +++---
 backend/src/main/kotlin/com/elekeza/backend/teacher/TeacherController.kt               |  7 ++++-
 6 files changed, 60 insertions(+), 16 deletions(-)
```

Plus the two new untracked files (`GuardianAccessService.kt`, `GuardianRevocationAuthorizationTest.kt`) which do not appear in `git diff` until staged.

Full working-tree diff including the pre-existing Docker files:

```console
$ git diff --stat
 backend/.dockerignore                              |  7 +++++
 backend/Dockerfile                                 | 14 ++++++---
 …analytics/AnalyticsController.kt                  | 11 +++++---
 …guardian/GuardianReportsController.kt             |  7 +++--
 …guardian/GuardianWardDetailController.kt          |  9 +++---
 …institution/GuardianLinkRepository.kt             | 33 ++++++++++++++++++++++
 …personalization/PersonalizationService.kt          |  9 +++---
 …teacher/TeacherController.kt                       |  7 ++++-
 frontend/src/config/navigation.ts                  |  2 ++
 frontend/src/config/routes.ts                      |  2 ++
 frontend/src/features/auth/screens/LoginScreen.tsx |  7 +++++
 11 files changed, 88 insertions(+), 20 deletions(-)
```

**Correction (24 November 2026):** the R-01 production figure above was recorded as 63/20 and did not match the tree; the six R-01 files measure **60 insertions / 16 deletions** (`git diff --numstat`). The full-tree totals in this block are the 23 November capture and are now stale: the privacy-erasure remediation of 24 November adds four more files, so the live tree shows **15 files changed, 135 insertions(+), 24 deletions(-)**. See §8.

---

## 4. Branch and history integrity

| Check | Result |
|---|---|
| Current branch | `consolidation/2026-11-19` (same as start) |
| HEAD commit | `fa6e7aa` (same as start) |
| Ahead / behind upstream | in sync (`git status -sb`) |
| New commits | 0 |
| Modified refs | 0 |
| Rewritten history | none |
| Stashes created | none |
| Previously-uncommitted work lost | none |

The three disconnected histories documented in `ELEKEZA_GIT_LINEAGE_AUDIT.md` were not touched: `origin/main` and `origin/staging` remain as they were. Repointing them is roadmap item R-04 and requires owner authorisation.

---

## 5. How to review, stage or revert this change set

**Review the exact production diff:**

```bash
git diff -- backend/src/main/kotlin/com/elekeza/backend/guardian \
             backend/src/main/kotlin/com/elekeza/backend/institution/GuardianLinkRepository.kt \
             backend/src/main/kotlin/com/elekeza/backend/personalization \
             backend/src/main/kotlin/com/elekeza/backend/analytics \
             backend/src/main/kotlin/com/elekeza/backend/teacher
```

**Stage only the R-01 files (leaving pre-existing work untouched):**

```bash
git add backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianAccessService.kt \
        backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianWardDetailController.kt \
        backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianReportsController.kt \
        backend/src/main/kotlin/com/elekeza/backend/institution/GuardianLinkRepository.kt \
        backend/src/main/kotlin/com/elekeza/backend/personalization/PersonalizationService.kt \
        backend/src/main/kotlin/com/elekeza/backend/analytics/AnalyticsController.kt \
        backend/src/main/kotlin/com/elekeza/backend/teacher/TeacherController.kt \
        backend/src/test/kotlin/com/elekeza/backend/guardian/GuardianRevocationAuthorizationTest.kt
```

**Revert the remediation without touching anything else:**

```bash
git checkout -- backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianWardDetailController.kt \
                backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianReportsController.kt \
                backend/src/main/kotlin/com/elekeza/backend/institution/GuardianLinkRepository.kt \
                backend/src/main/kotlin/com/elekeza/backend/personalization/PersonalizationService.kt \
                backend/src/main/kotlin/com/elekeza/backend/analytics/AnalyticsController.kt \
                backend/src/main/kotlin/com/elekeza/backend/teacher/TeacherController.kt
rm backend/src/main/kotlin/com/elekeza/backend/guardian/GuardianAccessService.kt \
   backend/src/test/kotlin/com/elekeza/backend/guardian/GuardianRevocationAuthorizationTest.kt
```

(Reverting restores the vulnerability. The regression suite is the guard against an accidental revert: it fails 6/12 if the old behaviour returns.)

---

## 6. Recommended commit (not performed)

For the repository owner, a single commit is appropriate:

```
fix(security): enforce guardian-link lifecycle on every ward-data endpoint

Three endpoints (ward detail, guardian reports, learning-support) authorised a
guardian by matching only (guardianId, learnerId), ignoring is_active,
revoked_at and expires_at. A revoked guardian therefore kept reading the
child's name, SNE classification, scores and support profile — reproduced
live with 6/12 failing regression tests. The lifecycle predicate dates from
1aa51b9 (2026-09-03) vs currentlyActive() in f735e2d (2026-09-26), and these
controllers were never retrofitted.

All guardian-scoped reads now go through GuardianAccessService, which resolves
the relationship in SQL against current persisted state and fails closed.
Adds 12 database-backed regression tests; full suite 429/429.
```

No attribution footer is proposed here because the commit is the owner's action; add one only if the repository's convention requires it.

---

## 7. Git report verdict

**PASS.** The remediation is uncommitted, unpushed, confined to the guardian authorization path, and the pre-existing working tree is intact and classified. Nothing in Git history was altered, and the evidence needed to review, stage, commit or revert the change set is recorded above.
