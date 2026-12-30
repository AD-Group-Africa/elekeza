# Elekeza — Sprint 2 Repository Preservation Report

**Date:** 2026-12-14
**Branch:** `consolidation/2026-11-19`
**HEAD:** `6247791e8feda831bea3ca77f6cbdfc50d2bb37d` (`chore(docs): archive loose audit files…`)
**Authority:** Harrison Muturi, Founder & CEO, AD Group
**Status:** Preservation complete. No commit, push, reset, clean, checkout-over-changes or rebase was performed.

---

## 1. Purpose

The working tree held 266 deleted tracked files, 9 staged additions, 12 modified tracked files and
36 untracked files. Before any Sprint 2 edit, this task had to answer three questions:

1. Can the current working tree be recovered exactly?
2. Which deletions are intentional consolidation and which are accidental loss?
3. What is a safe baseline and recovery strategy that preserves founder and team work?

## 2. Backup created

Location: `backups/sprint2-2026-12-14T1520/`

| Artefact | Size | What it preserves | Verification |
|---|---|---|---|
| `all-refs.bundle` | 329 MB | Every ref and the full commit history | `git bundle verify` reported a complete history |
| `worktree.tar.gz` | 201 MB | Working tree: tracked, modified, untracked and deleted-marker state at backup time (1,655 entries; regenerable caches excluded) | sha256 `3d2e92d925e5ef05d957ea75439f67bb2a70002aba823b856c3a4a9cf35b96bd` |
| `SHA256SUMS.txt` | — | Checksum of the worktree archive | re-checked with `sha256sum -c` |
| `manifests/HEAD.txt`, `branch.txt` | — | Exact commit and branch | recorded |
| `manifests/git-status.txt` | 314 lines | Full porcelain status | recorded |
| `manifests/deleted-files.txt` | 266 lines | Every deleted tracked path | recorded |
| `manifests/untracked-files.txt` | 48 lines | Every untracked path at backup time | recorded |
| `manifests/ignored-status.txt` | 432 lines | Ignored files (names only, not contents) | recorded |
| `manifests/diff-HEAD-stat.txt` | 285 lines | HEAD → worktree diff summary | recorded |
| `manifests/diff-worktree-stat.txt` | 276 lines | Unstaged diff summary | recorded |
| `manifests/diff-cached-stat.txt` | 10 lines | Staged diff summary | recorded |

The archive deliberately excludes `node_modules`, `.next`, `.next-e2e`, `.netlify`, `.gradle-*`,
virtual environments and the backup directory itself. Those are regenerable; source, documents,
migrations, configuration and credentials in the tree were included.

**Recovery commands (documented, not run destructively):**

```bash
# Full history
git clone backups/sprint2-2026-12-14T1520/all-refs.bundle elekeza-recovered

# Working tree as archived (inspect into a clean directory first)
mkdir elekeza-worktree-recovered
tar -xzf backups/sprint2-2026-12-14T1520/worktree.tar.gz -C elekeza-worktree-recovered
```

## 3. Change categorisation

Read-only analysis: `scripts/sprint2_analyse_changes.py` (compares deleted paths against current files).

| Category | Count | Interpretation |
|---|---|---|
| Deleted tracked files | 266 | Mostly superseded documentation removed by the consolidation commit intent |
| Staged additions | 9 | Audit artefacts and one integrity test (`ApplicationConfigIntegrityTest.kt`) |
| Modified tracked files | 12 (worktree) / 278 including all changed paths in HEAD diff | Founder/team consolidation work retained |
| Untracked files | 36 at final count (48 at backup time) | New audit/docs, evidence and Sprint 2 artefacts |
| Ignored files | 432 entries in status | Build outputs and caches; not source of truth |

### 3.1 Deletion verdicts

| Verdict | Count | Meaning |
|---|---|---|
| `ONLY_IN_GIT_HISTORY` | 259 | File exists nowhere on disk; content remains recoverable from Git history and the bundle |
| `RELOCATED_SIMILAR_NAME` | 7 | A file with a similar name exists elsewhere; mostly documentation and frontend files moved into the consolidated set |

Directory split of the 259 only-in-history files: `docs` 250, root 2, `ai-elewa` 3, `backend` 1,
`frontend` 3. The seven relocated files: `docs` 3, `frontend` 2, `ai-elewa` 1, `backend` 1.

Examples of only-in-history documents: `CHANGELOG.md`, `DECISIONS.md`, `docs/API.md`,
`docs/DEPLOYMENT.md`, `docs/DOMAIN_MODEL.md`, `docs/EL-NEW-02_DESIGN.md`, plus the older
`docs/AD_GROUP_*` and `frontend/docs/*` sets. They were superseded by the eight-file maintained set
(see README) and the December audit set. Their removal is consistent with the documented consolidation
intent; none is referenced by the current build.

### 3.2 Files that must not be restored

Restoring the 259 older documents would resurrect stale claims (for example the missing learner
dataset, superseded messaging and class-creation descriptions) that Sprint 2 explicitly corrects.
They are preserved in history and the bundle for audit, not for the working tree.

### 3.3 Files that must be kept

All current source, migrations (`V1`–`V22`), tests, configuration, `.env.example` files, evidence
folders, `release-evidence/`, `artifacts/audit-2026-12/` and the maintained documentation set. None was
deleted or reverted.

## 4. Comparison with HEAD

`git diff HEAD` shows 278 changed paths, 659 insertions and 55,773 deletions. The large deletion count
is dominated by the consolidated documentation removals; code changes are comparatively small and
reviewable. The working tree is **newer** than HEAD, so the baseline is the working tree plus this
backup — not a reset to HEAD.

## 5. Safe recovery and baseline strategy

1. **Baseline:** current working tree (uncommitted) on branch `consolidation/2026-11-19`.
2. **Primary recovery:** `all-refs.bundle` restores all history and branches.
3. **Secondary recovery:** `worktree.tar.gz` restores the exact working tree state at 2026-12-14 15:20.
4. **Selective recovery:** any deleted file can be read with
   `git show 6247791:<path>` or extracted from the bundle without touching the working tree.
5. **No destructive operation** is required or permitted to reach a known-good state.

## 6. Disk incident during the sprint

The host disk was at 100% (1.18 GB free at the start). During verification the following **regenerable
caches only** were removed:

- `frontend/.next` and `frontend/.next-e2e` (build output, 1.1 GB)
- `frontend/.netlify` (61 MB)
- stale duplicate Gradle caches `backend/.gradle-user-home`, `backend/.gradle-home`, later
  `backend/.gradle-user` (regenerated on demand; the machine-wide cache is `C:\Dev\gradle`)

No source, document, migration, credential, evidence or backup file was removed. A later frontend build
filled the disk again (ENOSPC); it was stopped and its partial `.next` output deleted. This is recorded
because it affected which checks could be repeated (see the master report).

## 7. Residual risks

- The backup is on the same physical disk as the repository; it protects against Git mistakes, not
  disk loss. Copy `backups/sprint2-2026-12-14T1520/` to external storage.
- 36 untracked files are not in any commit. They exist in the tar and on disk only; they are included
  in the archive by design.
- The working tree remains uncommitted by instruction. A founder-approved commit is the next step to
  make this state durable in history.

## 8. Conclusion

The repository is recoverable to both its full history and its exact working-tree state. The 266
deletions are intentional consolidation of superseded documents, not accidental source loss; 259 are
recoverable only from history and should stay there. No destructive Git command was used.
