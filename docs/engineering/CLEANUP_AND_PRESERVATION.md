# CLEANUP AND PRESERVATION REPORT

**Date:** 2026-12-13
**Status:** Plan and evidence. **No destructive action taken.** Phase B needs owner authorisation.

## 1. Why cleanup did not run

The working tree holds **297 uncommitted entries** (266 deletions, 9 modified, 9 staged additions,
13 untracked). The repository records no owner, branch or task for this work. The operating rules say
not to discard uncommitted work without establishing its ownership and purpose. Committing or
reverting it would change the state the founder has been reviewing for weeks. Both are decisions for
the founder, not for an automated cleanup.

What this programme did instead:
- established the purpose of the deletions (documentation consolidation — the pattern is coherent);
- checked which deleted files contain unique content (see §3);
- wrote the plan in §5 with a verification step for every item;
- added only new files under `docs/engineering/`, `docs/security/` and `docs/commercial/`.

## 2. Classification of the 266 deletions

| Class | Count | Decision |
|---|---|---|
| Superseded audit snapshots (`docs/archive/`, old `docs/audit/`) | 183 | Delete with the consolidation commit. Git history keeps them. |
| Flattened folders (`docs/deployment/`, `docs/operations/`, `docs/pilot/`, `docs/reports/`, `docs/release/`, `docs/architecture/`, `docs/integrations/`) | ~31 | Delete, except the 3 files in §3. |
| Redundant service READMEs and root notes | 8 | Delete. The root README replaces them. |
| Loose documents with unique operational content | 5 | **Restore 3** (see §3). |
| Engineering notes (`ai-elewa/tools/*.md`) | 3 | Delete; no references. |
| Other loose docs | ~36 | Delete after the review in §3. |

## 3. Files that must be restored before the consolidation is committed

Spot-checked against `HEAD`. None of these is referenced by the 7 consolidated documents.

| File | Lines at HEAD | Unique content | Action |
|---|---|---|---|
| `docs/PAYMENT-EDGE-ALLOWLIST-OPERATIONS.md` | 112 | M-Pesa callback allowlist and edge operations | Restore to `docs/operations/` |
| `docs/PAYMENT-DARAJA-SANDBOX-VERIFICATION.md` | 188 | Record of what was tested against Daraja | Restore to `docs/operations/` |
| `docs/GOVERNANCE-DECISION-REGISTER.md` | 122 | Dated decisions with owners | Restore to `docs/operations/` |
| `docs/AI_ARCHITECTURE.md` | 70 | Pipeline detail | Merge into `docs/ARCHITECTURE.md` or restore |
| `docs/EL-NEW-02_DESIGN.md` | 67 | Design of the messaging fix (now implemented) | Optional; history is enough |

## 4. What must be preserved (no exceptions)

- All 21 Flyway migrations, including `V2__seed_demo.sql` (gated in prod).
- `backend/src/**`, `frontend/src/**`, `ai-elewa/**` source and tests.
- `docs/SECURITY-AND-PRIVACY.md`, `docs/ROADMAP-AND-RELEASE.md` and the other consolidated docs.
- `release-evidence/**` and `e2e-evidence/**` (screenshots, 6 videos, logs).
- `docs/audit/2026-12/**` (10 reports plus 2 screenshots).
- `.env.example`, `docs/operations/ELEKEZA_STAGING_ENV_TEMPLATE.env` (names only, no values).
- `.github/workflows/ci.yml`, `render.yaml`, the compose files.
- Git history, all 20 branches and 12 tags.
- The 9 modified files and 13 untracked files in the tree — including `README.md`.

## 5. Ordered cleanup plan

| # | Action | Verification | Risk |
|---|---|---|---|
| 1 | Restore the 3 unique documents from HEAD | Files exist and are referenced in README | None |
| 2 | Commit the consolidation (266 deletions + 7 docs + README + restores) on a new branch `docs/consolidation-final` | `git status` clean; `git diff --stat HEAD` shows only intended files | Medium — changes tree state |
| 3 | Remove AI debug residue (`*.log`, `repomix-ai.xml`, `config.py.before-qwen.ps1`) | `git ls-files ai-elewa \| grep -E '\.log$\|repomix\|before-qwen'` is empty | Low |
| 4 | Correct `.gitignore` for backend, frontend and AI output | `git status --ignored` marks build output ignored | Low |
| 5 | Delete or archive `.gitlab-ci.yml` after confirming GitHub CI coverage | CI run on the branch | Low |
| 6 | Remove the Redis service from compose/Render until code uses it | `grep -r redis` in backend source is empty; manifests match | Low |
| 7 | Add `server.port: ${PORT:8080}` | Boot with `PORT=8097` binds 8097 | Low |
| 8 | Correct the roadmap/feature matrix for EL-NEW-02 and EL-F-007 | No "open" marker remains | None |
| 9 | Map and consolidate duplicate analytics controllers | Route snapshot before/after | Medium |
| 10 | Retire `elekeza-final-journey-audit/` into `docs/audit/` | Folder gone; content preserved | Low |

## 6. Repository health after the plan

- One authoritative document per topic: 7 consolidated docs + `docs/engineering/` reports +
  `docs/operations/` runbooks.
- No generated logs or build output in the tree.
- One CI system.
- One deployment manifest set that matches the code (no unused Redis).
- A clean `git status` at the consolidation head.

## 7. Changes made by this programme

| Path | Change |
|---|---|
| `docs/engineering/REPOSITORY_AUDIT.md` | New |
| `docs/engineering/CLEANUP_AND_PRESERVATION.md` | New (this file) |
| `docs/engineering/FEATURE_DEFECT_REGISTER.md` | New |
| `docs/engineering/JOURNEY_ACCEPTANCE_MATRIX.md` | New |
| `docs/engineering/TEST_EVIDENCE.md` | New |
| `docs/engineering/AI_SERVICE_ASSESSMENT.md` | New |
| `docs/engineering/DEPLOYMENT_ASSESSMENT.md` | New |
| `docs/engineering/BLOCKERS_REGISTER.md` | New |
| `docs/engineering/RELEASE_READINESS_2027.md` | New |
| `docs/security/SECURITY_ASSESSMENT_2027.md` | New |
| `docs/compliance/REGULATORY_AND_LICENSING_CHECKLIST.md` | New |
| `docs/commercial/*` | New (business plan, financial model, sales strategy, document pack) |
| `docs/FOUNDER_REPORT_2027.md` | New |

No existing file was edited, deleted or moved by this programme.
