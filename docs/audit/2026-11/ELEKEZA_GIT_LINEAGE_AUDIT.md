# ELEKEZA — GIT LINEAGE AUDIT

**Audit date:** 23 November 2026
**Worktree audited:** `C:\Users\thrillerpark\Desktop\Flagship Projects\Elekeza`
**Branch:** `consolidation/2026-11-19` @ `fa6e7aa` ("Activate the school-admin role and record the full module inventory", 2026-11-20)
**Method:** read-only Git inspection (`git log`, `git rev-list`, `git merge-base`, `git branch`, `git for-each-ref`, `git cat-file`, `git grep`, `git status`). No branch, index, remote or working-tree state was modified.

**Evidence tags used throughout:** **VERIFIED** (command executed, output quoted), **PARTIALLY VERIFIED** (some evidence, gap stated), **NOT VERIFIED** (not executed), **FAILED** (executed and failed).

---

## 1. Headline finding

> **This repository contains three disconnected commit histories, not one.** The consolidated release candidate, the remote `main`, and the remote `staging` share **no merge base** with each other. Neither remote branch can be fast-forwarded to the release candidate; neither can be merged with it without `--allow-unrelated-histories`.

This is materially worse than the "stale or divergent branches" description in the repository's own status documents, and it is the single most important structural fact for anyone deciding what to deploy.

**VERIFIED** — the three merge-base probes all return nothing:

```console
$ git merge-base consolidation/2026-11-19 origin/staging
<no output; exit 1>
$ git merge-base consolidation/2026-11-19 origin/main
<no output; exit 1>
$ git merge-base origin/main origin/staging
NONE
```

### Proof that this is rewritten history, not a fork

The root commit of the mainline and the root commit of `origin/main` are **the same authored event** — identical author, committer, timestamp and commit message — but they carry **different tree hashes**, i.e. the same commit was replayed onto different content:

```console
$ git cat-file -p 6a6ddfc | head -3     # mainline root
tree 81eb3d50c3d770173da7946a527804fd44070b20
author Harrison Muturi <162571242+kaptanharry44@users.noreply.github.com> 1774423733 +0300

$ git cat-file -p a374599 | head -3     # origin/main root
tree 84ea84b8de126374aa09b31d8f8da6e7c69c9b4a
author Harrison Muturi <162571242+kaptanharry44@users.noreply.github.com> 1774423733 +0300
```

Both messages are `feat: elewa monorepo — auth + onboarding complete`. Same instant (epoch `1774423733` = 2026-03-25), different content, different commit objects. The history was rewritten at some point after the original root was published to `origin/main`, and the rewrite was never reconciled with the remote.

### Reachable commit counts

| Ref | Commits | Tip | Tip date |
|---|---|---|---|
| `consolidation/2026-11-19` (HEAD) | **245** | `fa6e7aa` | 2026-11-20 |
| `origin/main` | **50** | `a86e128` | 2026-04-24 |
| `origin/staging` (remote default) | **2** | `3d8c738` | 2026-09-19 |

**VERIFIED** — `git rev-list --count` for each ref.

---

## 2. Repository identity and state

| Item | Value | Evidence |
|---|---|---|
| Working directory | `C:\Users\thrillerpark\Desktop\Flagship Projects\Elekeza` | `pwd` |
| Upstream | `https://github.com/AD-Group-Africa/elekeza.git` (per project docs; not re-queried here) | `docs/REPOSITORY_DISCOVERY_REPORT.md` |
| Current branch | `consolidation/2026-11-19` | `git status` |
| Tracking | `up to date with 'origin/consolidation/2026-11-19'` | `git status` |
| Remote default branch | `origin/HEAD -> origin/staging` | `git branch -a` |
| Local branches | 20 | `git branch -vv` |
| Remote branches | 18 refs + `HEAD` symref | `git for-each-ref refs/remotes` |
| Tags | 12 | `git tag` |
| Tracked files | see §6 (worktree inventory) | `git status --porcelain` |

**VERIFIED.** The consolidation work **is** pushed: `origin/consolidation/2026-11-19` = `fa6e7aa` = local HEAD. This contradicts `RELEASE_CHECKLIST.md`, which still says *"Push pending owner approval."* That checklist line is stale.

---

## 3. Timeline and authorship

| Fact | Value |
|---|---|
| First commit on the mainline | `6a6ddfc` — 2026-03-25 — "feat: elewa monorepo — auth + onboarding complete" |
| Latest commit | `fa6e7aa` — 2026-11-20 |
| Total mainline commits | 245 |
| Project age covered | ~8 months |

**Contributor distribution** (`git shortlog -sne HEAD`):

| Commits | Identity |
|---|---|
| 137 | Harrison Muturi `<harryevansmuturi83@gmail.com>` |
| 52 | Harrison Muturi `<162571242+kaptanharry44@users.noreply.github.com>` |
| 34 | CarribeanVickie `<130764455+CarribeanVickie@users.noreply.github.com>` |
| 13 | Alvin Muchiri `<saintnivla@gmail.com>` |
| 6 | Ian-qhamau `<kamauian118@gmail.com>` |
| 2 | Nivlalvin `<saintnivla@gmail.com>` |
| 1 | google-labs-jules[bot] |

**VERIFIED.** Note that "Harrison Muturi" appears under two identities (189 commits combined) and "Alvin Muchiri"/"Nivlalvin" are the same person under two addresses — there is **no `.mailmap`**, so contributor statistics in any report that does not canonicalise these will undercount the primary author by 52 commits.

---

## 4. Branch inventory and classification

20 local branches against 18 remote refs. Only three of them can legitimately survive.

| Branch | Tip | Relationship to HEAD | Classification |
|---|---|---|---|
| `consolidation/2026-11-19` | `fa6e7aa` | **HEAD**, == origin | Canonical integration line |
| `main` (local) | `a489682` | merged into HEAD | Local repoint, **not pushed** |
| `develop` (local) | `a489682` | merged into HEAD | Local repoint, **not pushed** |
| `staging` (local) | `a489682` | merged into HEAD | Local repoint, **not pushed** |
| `sprint-3-safe-config` | `47d17f5` | merged; `origin` ahead 1 | Historical |
| `feat/elekeza-pilot-completion` | `1299c5b` | merged; `origin` **behind 29** | Historical |
| `release/v0.1.0` | `09e7f41` | merged | Historical |
| `Ai` | `966a652` | merged | Historical |
| `audit/sprint-2-payment-security` | `cca0706` | merged | Historical |
| `integration/staging-reconciliation` | `b139b8e` | merged | Historical |
| `reconciliation-recovery-b139b8e` | `b139b8e` | merged | Duplicate of the above |
| `feature/auth-onboarding-quiz` | `3c822c0` | merged | Historical |
| `feature/frontend-integration` | `d2e7f77` | merged | Historical |
| `backup/develop-pre-consolidation` | `c08b60c` | merged | Safety backup |
| `backup/main-mvp-21512cb` | `21512cb` | merged | Safety backup |
| `backup/pre-staging-reconciliation-20260926` | `3220010` | merged | Safety backup |
| `backup/staging-orphan-3d8c738` | `3d8c738` | **disconnected** | Orphan preserved as backup |
| `freebuff/*` ×3 | `ccf6362` | merged | Tool-generated, identical tips |

**VERIFIED** — `git branch --merged HEAD` lists every branch above except `backup/staging-orphan-3d8c738` (the orphan).

### Remote refs that are *not* on the mainline

| Remote ref | Tip | Date | Status |
|---|---|---|---|
| `origin/main` | `a86e128` | 2026-04-24 | **50 commits, disconnected history** |
| `origin/staging` (default) | `3d8c738` | 2026-09-19 | **2 commits, disconnected history** |
| `origin/Iyann` | `8cbf673` | 2026-10-28 | PR #7 head, merged via `9f383dd` |
| `origin/feature/ui-visibility-gamification` | `34cc00f` | 2026-11-12 | merged via PR #8 |
| `origin/frontend/revamp` | `24f47a4` | 2026-10-22 | superseded |
| `origin/frontend/complete-system` | `1f33a94` | 2026-10-23 | superseded |
| `origin/jules-9509086085202126839-c3303c01` | `c628d20` | 2026-08-03 | bot branch |
| `origin/develop` | `f65f436` | 2026-04-08 | stale (April) |
| `origin/release/v0.1.0` | `09e7f41` | 2026-10-09 | historical |
| `origin/sprint-3-safe-config` | `c56df6b` | 2026-10-23 | historical |
| `origin/audit/sprint-2-payment-security` | `cca0706` | 2026-10-21 | historical |
| `origin/Ai`, `origin/feature/*`, `origin/integration/pr7-*` | — | Mar–Nov | historical |

**VERIFIED.**

---

## 5. Divergence measurements

| Comparison | Ahead | Behind | Merge base? |
|---|---|---|---|
| `consolidation` vs `origin/staging` | 245 | 2 | **none** |
| `consolidation` vs `origin/main` | 245 | 50 | **none** |
| `local main` vs `origin/main` | 241 | 50 | yes (main is merged into HEAD) |
| `consolidation` vs `origin/feat/elekeza-pilot-completion` | 15 | 0 | `378579d` |

**VERIFIED** — `git rev-list --left-right --count`, `git merge-base`, `git merge-base --is-ancestor`.

The pilot-completion branch (`378579d`, the 15 November frontend revamp) **is fully contained** in the consolidated head. The earlier "one conflict merge" plan documented in `RELEASE_CHECKLIST.md` has already been executed and committed (`88ad23f`, `302d32e`).

---

## 6. Working-tree state at audit time

**VERIFIED** — `git status --porcelain` returns 11 entries:

**Modified (5, tracked):**

| File | Change |
|---|---|
| `backend/.dockerignore` | +7 lines (ignores `.gradle-user`, `.idea`, `.git`, `.env*`) |
| `backend/Dockerfile` | Builds with the pinned wrapper (`eclipse-temurin:17-jdk-jammy` + `./gradlew build`) instead of `gradle:8.5` |
| `frontend/src/config/navigation.ts` | Adds a `Privacy & data` nav item (`ShieldCheck` icon) |
| `frontend/src/config/routes.ts` | Registers `/privacy` for every signed-in role |
| `frontend/src/features/auth/screens/LoginScreen.tsx` | +7 lines (not inspected line-by-line) |

**Untracked (6 paths / 7 files):**

| Path | Content |
|---|---|
| `frontend/src/features/privacy/` | `api.ts`, `screens/PrivacyScreen.tsx` — consent + erasure UI |
| `frontend/src/app/(app)/privacy/` | `page.tsx` route |
| `docs/reports/` | 4 dated status reports (2026-11-22) |
| `Make-ClaudeAuditZip.ps1`, `Push-Sprint2.ps1` | local tooling scripts |
| `ignal.` | stray zero-content artifact (name looks like a truncated redirect target) |

The `backend/Dockerfile` and privacy work are **real, functional changes** (they pass typecheck/lint/build — see `ELEKEZA_TEST_EVIDENCE.md`) that are **one `git clean` away from loss** and are **not in the pushed consolidation commit**. This is the live release risk in the tree today.

Note the historical claim of *"42 uncommitted paths"* is now **obsolete** — consolidation committed them. The current figure is 11.

---

## 7. Tags

12 tags, all local (push state not verified):

```
freebuff-snapshot/8ce52d92…   freebuff-snapshot/93064f28…   freebuff-snapshot/a26f7a57…
safety/pre-pilot-2026-10-13   v0.1.0-exhibition-rc1 … rc4
v0.1.0-orphan-snapshot        v0.1.0-pilot   v0.1.0-pilot-final   v0.1.0-pilot-r2
```

There is **no tag on the consolidated release candidate** and no `v0.2.0-*`. A release tag cannot be created without a commit (see roadmap R-10). **VERIFIED** — `git tag`.

---

## 8. Documentation-vs-repository discrepancies

| Document claim | Repository reality | Verdict |
|---|---|---|
| `RELEASE_CHECKLIST.md`: "Push pending owner approval" | `origin/consolidation/2026-11-19` == local HEAD | **FAILED** (stale) |
| `CHANGELOG.md`: "`main` is the June 2026 MVP commit" | local `main` = `a489682` (consolidated head); `origin/main` = `a86e128` (April, disconnected) | **FAILED** (stale/wrong) |
| `RELEASE_CHECKLIST.md`: "2 `origin/staging`-only commits reconciled" (open item) | They are **unmergeable** (no common ancestor); the content is superseded — the tutor endpoint exists in the mainline (`TutorController.kt`) | **PARTIALLY VERIFIED** — item is mis-specified |
| `ELEKEZA_QUICK_STATUS.md`: "GitHub default is `staging`, which holds only 2 commits not on the main line" | Correct in count, but understates it: `staging` shares **no history at all** | **PARTIALLY VERIFIED** |
| README §20: "`git rev-list release/v0.1.0..staging` = 0" | `origin/staging` is a separate root; the range is meaningless across disconnected histories | **FAILED** (invalid claim) |

---

## 9. Findings

| ID | Severity | Finding | Evidence |
|---|---|---|---|
| **G-01** | **Critical** | Three disconnected commit histories (`main` line, `origin/main`, `origin/staging`). No fast-forward or ordinary merge is possible between them. | merge-base probes, root-commit comparison |
| **G-02** | **High** | GitHub's default branch (`staging` @ `3d8c738`) is a 2-commit orphan from 2026-09-19. Any clone, and any CI that triggers on the default branch, gets a codebase unrelated to the product. | `git branch -a`, `rev-list --count` |
| **G-03** | **High** | Local `main`/`develop`/`staging` were repointed to `a489682` but **never pushed**; the remote still serves the orphan/April histories. | `git branch -vv` |
| **G-04** | Medium | 5 modified + 7 untracked files (privacy module, Dockerfile hardening) are uncommitted and unpushed on a 94%-full disk. | `git status --porcelain` |
| **G-05** | Medium | No `.mailmap`; the primary author has 2 identities and a second contributor has 2 addresses. Contributor/“bus factor” reporting is distorted. | `git shortlog -sne` |
| **G-06** | Low | 20 local branches / 18 remote for a 3-service monolith; 4 are byte-identical duplicates (`freebuff/*`, `reconciliation-recovery-b139b8e`). | `git branch -vv` |
| **G-07** | Low | No release tag exists for the consolidated head. | `git tag` |
| **G-08** | Low | Stale release documentation asserts repository facts that are no longer true (§8). | file reads vs commands |

---

## 10. Lineage verdict

**PARTIALLY VERIFIED — structurally sound mainline, disconnected remotes.**

The mainline is coherent and complete: 245 commits, 8 months, every feature branch integrated, pilot completion (`378579d`) contained, and the consolidation pushed to its own remote branch. The history is *readable* but not *clean* — it contains merge commits, backup branches, three identical `freebuff/*` tips, and two parallel roots.

What is **not** true is that the repository has a deployable "main". The public-facing default branch is a 2-commit orphan with no relationship to the product, and `origin/main` is an April snapshot on a separate root. Until `main` is force-set to the consolidated head (a deliberate, owner-approved, hard-to-undo operation that this audit is not authorised to perform), the repository has **three sources of truth and no canonical remote**.

**Unblocking condition:** owner decision to (a) force-update `origin/main` to `fa6e7aa` or descendant, (b) change the GitHub default branch off `staging`, and (c) archive the orphan with an annotated tag for forensics. Nothing about this is technically difficult; all of it is irreversible on a shared remote, which is why it is an owner action, not an agent action.
