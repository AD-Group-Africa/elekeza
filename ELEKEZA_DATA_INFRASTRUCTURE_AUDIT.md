# ELEKEZA — DATA INFRASTRUCTURE AUDIT

**Date:** 14 December 2026
**Scope:** the expected CSV corpus, actual repository data, schemas, import/export, validation,
database coverage and missing pipelines
**Classification vocabulary:** VERIFIED WORKING · VERIFIED INCOMPLETE · VERIFIED BROKEN ·
NOT IMPLEMENTED · NOT TESTED · BLOCKED BY EXTERNAL DEPENDENCY

---

## 1. Summary

**The expected 28 CSV datasets do not exist in this repository.** A recursive search for `*.csv`
returns zero files, and `git ls-files '*.csv'` returns zero tracked files. The claim of
"28 CSV files / 100 schools / 5,787 learners / 869 teachers" is therefore **unsupported by the
repository**. It cannot be imported, validated, analysed or used for training from this codebase.

What does exist is a working **learner import pipeline** with an 8-column CSV template, and a
database schema of 61 tables. There is **no export** at all.

| Expected input | Actual |
|---|---|
| 28 CSV datasets | **0 files.** Not tracked, not ignored, not untracked. Absent. |
| Defined schemas for those datasets | **No** schema files, samples, dictionary or provenance |
| Import pipeline for learner records | **One working pipeline**, 8 columns, verified live 10/10 |
| Export pipeline | **None** |
| Database model coverage | 61 tables across 21 migrations; covers learning, school, finance, privacy |
| Data validation | Partial: required names checked; invalid values silently defaulted; two columns dropped |
| Data quality reporting | **None** |
| Training / model use of learner data | **None** (and no model is trained in this repository) |

---

## 2. The 28-CSV corpus — evidence

| Check | Command | Result |
|---|---|---|
| Files anywhere in the tree | glob `**/*.csv` | 0 |
| Tracked files | `git ls-files '*.csv'` | 0 |
| Ignored `.csv` files | `.gitignore` contains no `*.csv` rule | none hidden by ignore rules |
| Referenced in docs | `docs/audit/2026-12/02_FEATURE_COMPLETION_MATRIX.md` (X-03), `04_DEFECT_AND_REPAIR_REGISTER.md` (D-08), `08_BLOCKERS_AND_DEPENDENCIES.md` (B-11) | Named as absent in prior audits too |

**Verdict: VERIFIED BROKEN claim.** The corpus is not in the repository. Do not present the
5,787-learner figure as validated data. Either the owner supplies the corpus with provenance, or
the claim is withdrawn.

---

## 3. The import pipeline that does exist

### 3.1 Endpoint and template

- `POST /api/institutions/{institutionId}/students/import` (multipart `file`)
- Restricted to `ADMIN` and `SCHOOL_ADMIN`; the institution is re-checked server-side against the
  caller (`InstitutionController.requireInstitutionAccess`).
- Template is generated in the browser by `StudentImportScreen.tsx`; there is no template file in
  the repository.

### 3.2 Expected schema (template) versus actual server reading

| # | Column | Template says | Server reads | Persisted? |
|---|---|---|---|---|
| 1 | `firstName` | required | required, non-blank | Yes — in `users.name` |
| 2 | `lastName` | required | required, non-blank | Yes — in `users.name` |
| 3 | `grade` | optional, Grade 1–12 / PP1 / PP2 | read into `ImportRow.grade` | **No — silently dropped** |
| 4 | `sneType` | DYSLEXIA / ADHD / AUTISM / INTELLECTUAL_DISABILITY / NONE | parsed; invalid value becomes `NONE` | Yes, in `learner_profiles` |
| 5 | `guardianEmail` | optional | optional | Yes, as a guardian account email |
| 6 | `guardianPhone` | optional | optional | **No — read then discarded** |
| 7 | `guardianName` | optional | optional | Yes, guardian display name |
| 8 | `guardianRelationship` | Mother / Father / Guardian / Sibling | normalised to PARENT / CAREGIVER / OLDER_SIBLING / LEGAL_GUARDIAN / OTHER | Yes, in `guardian_links` |

Source: `backend/src/main/kotlin/com/elekeza/backend/institution/InstitutionService.kt`,
`importStudentsFromCsv`.

### 3.3 Behaviour verified live

Upload of `demo-data/synthetic-learners.csv` (10 rows) through the real endpoint, against the dev
profile:

```
PASS  CSV import accepted (200)
import result: total 10 ok 10 failed 0
```

The response returns one-time learner and guardian credentials so the school can hand them out.
That is correct and important: with mock email, credentials would otherwise go nowhere.

### 3.4 Validation and integrity behaviour

| Behaviour | State | Note |
|---|---|---|
| Required first/last name | VERIFIED WORKING | Blank name → row failure with "Name required" |
| Row limit | VERIFIED WORKING (by code) | `MAX_IMPORT_ROWS = 1000` |
| File size limit | VERIFIED INCOMPLETE | Constant `MAX_IMPORT_BYTES = 2 MB` is declared but **not enforced** in the import method |
| Duplicate learner | VERIFIED WORKING (accidental) | Email is derived deterministically (`first.last.s{institutionId}@elekeza.school`), so a re-import fails the unique constraint and the row is reported as failed |
| Invalid `sneType` | VERIFIED INCOMPLETE | Silently becomes `NONE`; no row error, so a typo looks like "no support need" |
| Invalid guardian email | VERIFIED INCOMPLETE | No format validation before account creation |
| Duplicate guardian email | VERIFIED WORKING | Reuses the existing guardian account |
| Partial import | VERIFIED INCOMPLETE | Per-row try/catch; there is no all-or-nothing transaction, so a partial import is possible and is only visible in the result counts |
| Dry run / preview | NOT IMPLEMENTED | No preview before writes |
| Import audit trail | VERIFIED INCOMPLETE | A summary log line only; no per-row audit record |

**Data-integrity risk.** The two dropped columns are the most consequential defect found in this
area. A school can import a Grade 4 class and the grade silently disappears; the roster returns
`gradeLevel = null` for every learner (`InstitutionService.getStudents`). Any downstream grouping,
reporting or class assignment by grade cannot use the imported value. `guardianPhone` is likewise
accepted and discarded, so SMS contact data never reaches the database.

---

## 4. Export

**No export exists.** A search of `backend/src/main/kotlin` for `/export`, `csv export` or `Export`
returns nothing. Consequences:

- A school cannot take its roster, attendance, results or finance records out of Elekeza.
- A guardian cannot obtain a copy of their child's data in a portable form.
- Data-portability obligations are only partly met by the erasure/retention module.
- The absence of export is a pilot-readiness gap for institutions that require data ownership.

**Verdict: NOT IMPLEMENTED.**

---

## 5. Database model coverage

21 Flyway migrations create 61 tables. Coverage by domain:

| Domain | Tables (examples) | State |
|---|---|---|
| Identity | `users`, `refresh_tokens`, `password_reset_tokens` | VERIFIED WORKING |
| Institution / people | `institutions`, `guardian_links` | VERIFIED WORKING |
| Learner | `learners`, `guardians`, `learner_profiles`, `lesson_progress`, `learning_streaks` | VERIFIED WORKING, legacy dual identity remains |
| Content | `content`, `lesson_sections`, `key_terms` | VERIFIED WORKING |
| Quiz / exam | `quizzes`, `quiz_questions`, `quiz_attempts`, `quiz_answers`, `exams`, `exam_attempts`, … | VERIFIED WORKING |
| School operations | `classes`, `class_sessions`, `attendance`, `fee_structures`, `charges`, `payments`, `allocations` | VERIFIED WORKING |
| Personalization | `content_adaptations`, `adaptation_events`, `accessibility_profiles` | VERIFIED WORKING |
| Curriculum | `curriculum_*`, `competency_progress` | VERIFIED WORKING |
| Calendar / support | `deadlines`, `support_flags`, `interventions` | VERIFIED WORKING |
| Privacy | `consent_records`, `erasure_logs` (V21) | VERIFIED WORKING |
| Flags / billing / devices | `feature_flag_overrides`, plan and device tables | VERIFIED WORKING |

Known schema debt (unchanged, documented):

- `users.institution_id` is a soft reference (no foreign key). Isolation is enforced in services
  and by tests, not by the database.
- Legacy `learners` / `guardians` tables coexist with `users(id)`-scoped domains.
- There is no per-learner deletion workflow. Account erasure anonymises the `users` row; per-learner
  academic deletion has no supported path.
- The migration history has not been re-applied to a fresh PostgreSQL 16 instance in this audit.

---

## 6. Missing data pipelines

| Pipeline | State | Consequence |
|---|---|---|
| Ingestion of the 28-CSV corpus | NOT IMPLEMENTED | No analysis or training is possible |
| Dataset provenance / data dictionary | NOT IMPLEMENTED | No way to know what the claimed corpus contains |
| Bulk export (CSV/PDF) | NOT IMPLEMENTED | Data lock-in; weak portability |
| School-level reporting export | NOT IMPLEMENTED | Reports are screen-only |
| Data-quality report over imported rows | NOT IMPLEMENTED | Silent defaults and dropped columns go unnoticed |
| Per-learner deletion / retention execution | VERIFIED INCOMPLETE | Account-level erasure only |
| Backup verification in this audit | NOT TESTED | `scripts/db-backup.sh` and `db-restore-drill.sh` exist |

---

## 7. Synthetic demonstration data prepared

To support the institutional demonstration without any real child data, this audit added:

| File | Content |
|---|---|
| `demo-data/synthetic-learners.csv` | 10 fictional learners, names ending in "Demo", `example.com` guardians, placeholder `+2547000000xx` phones |
| `demo-data/README.md` | Explicit label that every record is fictional, plus usage rules |

The file uses all five importable SNE values, four learners without a guardian, and a mix of
grades. It was imported live: 10 rows, 10 created, 0 failed. It does **not** represent the absent
28-CSV corpus and must not be described as such.

---

## 8. Findings register

| ID | Finding | Classification |
|---|---|---|
| DI-01 | 28-CSV corpus absent from the repository | VERIFIED BROKEN (claim) |
| DI-02 | Learner CSV import works end to end | VERIFIED WORKING |
| DI-03 | One-time credentials returned for learners and guardians | VERIFIED WORKING |
| DI-04 | `grade` column is accepted then discarded | VERIFIED INCOMPLETE |
| DI-05 | `guardianPhone` is accepted then discarded | VERIFIED INCOMPLETE |
| DI-06 | Invalid `sneType` silently becomes `NONE` | VERIFIED INCOMPLETE |
| DI-07 | Declared 2 MB import limit is not enforced | VERIFIED INCOMPLETE |
| DI-08 | Import is per-row, not transactional | VERIFIED INCOMPLETE |
| DI-09 | No CSV/PDF export anywhere | NOT IMPLEMENTED |
| DI-10 | No data-quality report for imports | NOT IMPLEMENTED |
| DI-11 | No per-learner deletion workflow | NOT IMPLEMENTED |
| DI-12 | 61 tables across 21 migrations; schema domain coverage is broad | VERIFIED WORKING |
| DI-13 | Fresh PostgreSQL migration for this HEAD | NOT TESTED |
| DI-14 | Backup/restore drill | NOT TESTED |

---

## 9. Recommended actions (in order)

1. Withdraw the 28-CSV / 5,787-learner claim, or supply the corpus with provenance. Decide before
   any institutional conversation.
2. Fix the two silent data losses: persist `grade` (or remove the column from the template) and
   persist `guardianPhone`.
3. Make invalid `sneType` a row error instead of a silent `NONE`.
4. Enforce the declared 2 MB import limit.
5. Add CSV export for roster, attendance, results and finance.
6. Add a per-import quality summary (accepted, rejected, defaults applied).
7. Run the PostgreSQL 16 migration and backup/restore gates.
