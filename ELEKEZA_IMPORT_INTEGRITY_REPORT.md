# Elekeza — Learner Import Integrity Report

**Date:** 2026-12-14
**Scope:** `POST /api/institutions/{id}/students/import` and the learner fields it writes
**Status:** Fixed and regression-tested. No learner record already in a database can be repaired
retroactively, because the discarded values were never stored.

---

## 1. Defect

The CSV importer and the downloadable template advertise eight columns:

```text
firstName,lastName,grade,sneType,guardianEmail,guardianPhone,guardianName,guardianRelationship
```

Before this sprint the importer parsed `grade` and `guardianPhone` but never wrote them. It also
converted any unrecognised SNE value into `NONE` without telling the school.

### 1.1 Root causes

| Field | Root cause (verified in the pre-fix code at HEAD) |
|---|---|
| `grade` | Parsed into an `ImportRow`, then dropped. `LearnerProfile` had no grade column or property, so nothing could persist it. The roster also had nothing to return. |
| `guardianPhone` | Parsed into the row, used only as a trigger to create a guardian, then dropped. The guardian `User` was saved without `phone`. |
| `sneType` | `SneType.valueOf(row.sneType)` was wrapped in `catch (IllegalArgumentException) { SneType.NONE }`. A typo such as `DISLEXIA` silently became `NONE`. |
| Row atomicity | The learner `User` and profile were saved **before** guardian validation. A later failure could leave a learner with no guardian and no usable error. |
| Header / size / volume | No header check, no file-size cap and no row cap. A wrong-column file could be read as the wrong field. |

These were not display bugs: the values never reached the database. No existing record can be
back-filled from the import, because the source CSV is not stored.

## 2. Correct behaviour implemented

### 2.1 Validation before any write

Each row is now converted to a `ValidatedRow` before the first database call. A rejected row creates
nothing: no learner, no profile, no guardian account and no guardian link.

### 2.2 Field rules

| Column | Rule | Rejection message (field) |
|---|---|---|
| `firstName`, `lastName` | Both required | `Name required` |
| `grade` | Blank → stored as `null`; `Grade 1`–`Grade 12` (case/space tolerant), bare `1`–`12`, `PP1`, `PP2` → normalised to `Grade N` / `PP1` / `PP2` | `grade '…' is not recognised. Use Grade 1–12, PP1 or PP2` |
| `sneType` | Blank → `NONE`; otherwise must match `DYSLEXIA`, `ADHD`, `AUTISM`, `INTELLECTUAL_DISABILITY`, `NONE` (case, space and hyphen tolerant) | `sneType '…' is not valid. Use one of: …` |
| `guardianEmail` | Optional; must be a valid address if present | `guardianEmail '…' is not a valid email address` |
| `guardianPhone` | Optional; 7–15 digits, optional leading `+`; spaces, `-` and `()` removed | `guardianPhone '…' is not a valid phone number` |
| `guardianName` | Optional; stored on a newly created guardian | — |
| `guardianRelationship` | Optional; normalised (`Mother` → `PARENT`, `Father` → `PARENT`, `Sibling` → `OLDER_SIBLING`, etc.) | Invalid values fall back to `PARENT` (documented behaviour) |

A guardian name or relationship without an email **and** without a phone is rejected, because there is
no way to contact or identify that guardian.

### 2.3 Persistence

- `learner_profiles.grade_level` added by forward-only migration
  `V22__learner_grade_level.sql` (nullable; no existing row is rewritten).
- `LearnerProfile.gradeLevel` maps the column.
- Guardian phone is written to `users.phone` on creation, and filled in on an existing guardian only
  when that guardian has no phone (never overwritten).
- Guardian links are de-duplicated.
- The school roster (`GET /institutions/{id}/students` → `StudentSummary.gradeLevel`) returns the saved
  grade, and `GET /api/teacher/students` now returns `gradeLevel` too, so the school dashboard's
  "Students by Grade" and the learner register can display it.

### 2.4 File-level guards

- Header must be a **leading, in-order subset** of the template columns. This rejects mislabelled or
  reordered files while keeping the original 2-column (`firstName,lastName`) imports valid.
- 2 MB file cap.
- 1000 data-row cap.
- Duplicate generated login produces an actionable row error, not a second account.

## 3. Files changed

| File | Change |
|---|---|
| `backend/src/main/kotlin/com/elekeza/backend/institution/InstitutionService.kt` | Validation-first import; grade/phone persistence; SNE errors; header, size and row guards; roster grade |
| `backend/src/main/kotlin/com/elekeza/backend/learner/LearnerProfile.kt` | `gradeLevel` property mapped to `grade_level` |
| `backend/src/main/resources/db/migration/V22__learner_grade_level.sql` | New nullable column (forward-only) |
| `backend/src/test/kotlin/com/elekeza/backend/institution/InstitutionCsvImportTest.kt` | 13 regression tests |
| `backend/src/main/kotlin/com/elekeza/backend/teacher/TeacherController.kt` | `StudentDto.gradeLevel` so the admin UI can group/display grades |
| `frontend/src/features/admin/api.ts`, `frontend/src/features/admin/screens/SchoolAdminDashboardScreen.tsx` | Read `gradeLevel` instead of a never-returned `grade` field |

## 4. Regression tests (13, all passing)

`InstitutionCsvImportTest` (MockMvc, real persistence through H2/PostgreSQL-mode):

1. Valid import persists grade, SNE type and guardian phone.
2. Bare grade number and lowercase SNE type are normalised.
3. Blank grade and blank SNE type stay empty and `NONE`.
4. Invalid grade fails the row and creates no learner.
5. Invalid SNE type fails instead of silently becoming `NONE`.
6. Invalid guardian email fails the row.
7. Invalid guardian phone fails the row.
8. Guardian name/relationship without a contact fails the row.
9. Re-importing the same learner gives an actionable duplicate error.
10. A wrong header rejects the whole file before any write.
11. A file over 2 MB is rejected.
12. More than 1000 data rows is rejected.
13. Imported grade is returned in the school roster.

Run: `cd backend && ./gradlew cleanTest test --tests "*InstitutionCsvImportTest*" --console=plain`
Result: **13 tests, 0 failures, 0 errors** (also re-ran the existing 11 tenancy tests: 11/11 pass).

## 5. Live verification

In a real Chromium session, the school-admin import screen accepted a synthetic 2-row CSV with the full
header and reported **"Import complete — 2 students added · 0 failed"**, showed both one-time learner
logins and the guardian login. The same records then appeared in the class enrolment list. Screenshot:
`sprint2-evidence/browser/shots/04-schooladmin-learner-registration-import.png`.

The admin dashboard was re-checked after the grade display fix; see the browser report for the exact
result and the one field that still uses a different endpoint.

## 6. Backward compatibility

- The old 2-column file is still accepted.
- Blank optional columns keep the old defaults (`NONE`, `PARENT`, no guardian).
- No applied migration was edited; V22 is additive and nullable.
- The API response gains one field (`gradeLevel`); no field was removed or retyped.

## 7. Residual risks

- **No backfill:** learners imported before this fix have no stored grade or guardian phone. Schools
  must re-import or edit those records. There is no source data in the repository to reconstruct them.
- **Relationship fallback:** an unrecognised relationship still becomes `PARENT` rather than an error.
  This is deliberate backward compatibility; the allowed list is documented in the import screen.
- **Row rollback on unexpected database errors:** expected validation failures write nothing. A rare
  database error after the learner insert is caught per row and reported, but the whole-import
  transaction boundary should be reviewed if partial rows are ever observed.
- **Two learner-list endpoints:** the admin dashboard uses `/teacher/students` (now returns grade); the
  learner register uses the institution learners endpoint and a different `grade` field. Both were
  checked in the browser; future consolidation should use one DTO.

## 8. Conclusion

Grade, SNE type, guardian email, phone, name and relationship are now either persisted or rejected with
a field-level reason. No path in the importer silently discards validated input. The change is covered
by 13 regression tests and was exercised through the real UI.
