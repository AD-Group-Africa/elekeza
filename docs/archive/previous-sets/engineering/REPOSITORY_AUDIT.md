# ELEKEZA — REPOSITORY AUDIT (2027 PROGRAMME)

**Audit date:** 2026-12-13
**Auditor:** Buffy (automated engineering review)
**Repository:** `https://github.com/AD-Group-Africa/elekeza.git`
**Branch:** `consolidation/2026-11-19`
**HEAD:** `6247791` — "chore(docs): archive loose audit files, flatten small folders, delete root logs" (2026-12-02)

This audit is read-only. No file was edited, moved, committed, pushed or deployed to produce it.
All numbers below were measured on 2026-12-13 unless marked *inherited*.

---

## 1. Actual repository state

| Item | Measured state |
|---|---|
| Default branch on the remote | `staging` (not `main`) |
| Local branches | 20 |
| Tags | 12 (latest `v0.1.0-pilot-r2`) |
| HEAD vs `origin/staging` | ahead 253, behind 2 |
| HEAD vs `origin/consolidation/2026-11-19` | ahead 8 |
| Working tree | **297 entries**: 266 unstaged deletions, 9 modified, 9 staged additions, 13 untracked |
| Stashes | 0 |
| Tracked size | ~29 MB |
| Merge conflict | none |

**The tree does not equal the commit.** Anyone who tests the working tree (as this audit did) tests
code that is not on any branch. Anyone who checks out `6247791` gets a tree with 266 files still
present. This difference is invisible in CI.

### What the 266 unstaged deletions are

| Group | Count | Assessment |
|---|---|---|
| `docs/archive/**` | 121 | Superseded audit snapshots. Recoverable from git. Safe to drop from the tree. |
| `docs/audit/**` (pre-2026-12) | 62 | Superseded weekly audit reports. Recoverable. Safe to drop. |
| `docs/deployment/**`, `docs/operations/**`, `docs/pilot/**`, `docs/reports/**`, `docs/release/**` | 31 | Flattened into the 7 consolidated docs. Mostly duplicated. |
| `frontend/docs/**`, `backend/README.md`, `backend/HELP.md`, `frontend/README.md`, `CHANGELOG.md`, `DECISIONS.md` | 8 | Redundant with the root README / docs set. |
| Unique operational content | 3–5 | **See §9. Some of these must be restored.** |
| `ai-elewa/tools/*.md` (3 files) | 3 | Engineering notes; not referenced. |
| Other loose docs (`docs/*.md`) | ~35 | Superseded by the consolidated set, with exceptions below. |

These deletions are **staged nowhere** and belong to work already in progress before this audit.
They were left untouched, as required.

---

## 2. Actual architecture

```
Browser / PWA (Next.js 16, React 19)
        │  HTTPS, cookie session + CSRF
        ▼
Spring Boot 3.2.4 API (Kotlin 1.9.23, Java 17)  ──► PostgreSQL 16 (Flyway V1–V21)
        │  X-Internal-Key (fail-closed)                 (prod); H2 (dev/test)
        ▼
FastAPI AI service (Python, port 8000)  ──► Groq / Anthropic / OpenAI / Google
        │
        └── Langfuse tracing (optional)

Redis: provisioned in docker-compose, **not consumed by any backend code** (verified: 0 code
references). It is a deployment requirement with no current purpose.
```

Three independently deployed services. The frontend talks only to the backend. The backend talks to
the AI service. There is no direct browser→AI path (proxy through `TutorController`).

---

## 3. Source-file inventory (measured)

| Area | Files | Notes |
|---|---|---|
| Backend Kotlin | **243** | 48 controller classes in 46 files; 237 route mappings |
| Backend tests | 66 test files | 433 tests |
| Flyway migrations | 21 (`V1`–`V21`) | Includes seed data in `V2` |
| Frontend TSX | 174 | 23 feature folders |
| Frontend routes | 62 `page.tsx` | Build emits 63 route entries (62 pages + `_not-found`) |
| Frontend tests | 14 files | Vitest |
| Playwright specs | 9 | Not run in this audit |
| AI Python (first-party) | 52 | `endpoints/`, `pipeline/`, `models/`, `prompts/`, `utils/` |
| AI tests | 19 test modules | Not run in this audit (dependencies + live server needed) |
| Deployment config | 7 | `render.yaml`, 3 × docker-compose, 2 × CI, `.gitlab-ci.yml` |

**Correction to earlier reporting:** the previous narrative cited 177 Kotlin sources, 190 routes and
723 `TODO`/`FIXME` markers in `ai-elewa`. None of these reproduce.
Measured today: 243 Kotlin files, 237 route mappings, and **0** `TODO`/`FIXME` markers in first-party
Python. The 723 figure matched Python including `.venv` site-packages, not project code. Use the
numbers in this table.

---

## 4. Dependency inventory

| Service | Key dependencies | Risk |
|---|---|---|
| Backend | Spring Boot 3.2.4, Kotlin 1.9.23, Java 17, PostgreSQL driver 42.7.14, Flyway 11.20.3, jjwt 0.12.5, PDFBox 3.0.2, POI 5.2.5, Bucket4j 8.0.1 | Spring Boot 3.2.4 is out of OSS support. Flyway 11 is pinned because Boot 3.2.4 calls a removed API. |
| Frontend | Next 16.4.6, React 19.2.3, TanStack Query 5, Axios, Recharts, next-pwa 5.6.0, Capacitor 8.4.1 | `next-pwa` is unmaintained and is retained only for runtime caching. Capacitor pulls Android tooling into a web programme. |
| AI | FastAPI 0.115, uvicorn 0.30.6, Groq 1.4.0, Anthropic 0.34.0, OpenAI 1.45.0, google-generativeai 0.8.1, Langfuse 2.51.3, pytesseract, textstat 0.7.3 | Four provider SDKs at once. `google-generativeai` is superseded upstream. textstat pins `setuptools<81`. |
| Build | Node 20+, Gradle wrapper, Python 3.x + venv | No lockfile policy: `frontend/package.json` uses caret ranges; `package-lock.json` is the only pin. |

Unused/duplicated dependencies: `serialize-javascript` and `follow-redirects` appear only as
`overrides` (advisory pins). Redis has no client library in the backend, which confirms it is unused.

---

## 5. Duplicated and abandoned implementations

| Item | Evidence | Disposition |
|---|---|---|
| Two attendance sources of truth | `AttendanceController` (`/api/attendance/...`) and `ClassManagementController` (`/api/attendance/classes`) both own class routes | Keep. They share a path prefix deliberately; verify no route collision. |
| Two assignment controllers | `assignments/AssignmentController` and `teacher/AssignmentController` | Not a defect if paths differ; needs a route map check. |
| Two analytics controllers | `AnalyticsController`, `EngagementController` | Overlap on engagement metrics. Candidate for consolidation. |
| Two messaging paths | `notification/MessageController` (human threads) and `NotificationService`/`NotificationController` (system notices) | Deliberate split; document it. |
| `elekeza-final-journey-audit/` | Root-level folder, untracked/legacy | Archive or remove after owner review. |
| Root `.next/` and `node_modules/` | Build output in the working tree | Must stay ignored, never committed. |
| `ai-elewa/*.log`, `repomix-ai.xml`, `config.py.before-qwen.ps1` | Debug residue next to source | Remove from the tree (gitignored), keep locally. |
| `backend/build/`, `artifacts/` | Build/test output, some staged into git (`artifacts/audit-2026-12/npm-audit.json`) | Do not commit raw artefacts; commit findings instead. |
| `.gitlab-ci.yml` | No GitLab remote exists | Orphaned. Archive or delete after verifying GitHub CI covers all jobs. |

### Documentation contradiction found

`docs/ROADMAP-AND-RELEASE.md` lists two items as open that the code already contains:

- **EL-NEW-02** (messages stored sender-only) — fixed in `MessageController` and `V17`; the roadmap
  text is stale.
- **EL-F-007** (class creation) — `ClassManagementController` now exposes `POST /api/attendance/classes`
  with tenant scoping and audit logging; the roadmap and `02_FEATURE_COMPLETION_MATRIX.md` still say
  "seed-only".

This is a documentation defect, not a code defect. It makes the product look less complete than it is
and hides two delivered P1/P2 items. Correcting it is a one-line change per document and needs no
code work.

---

## 6. Security concerns (summary — full detail in `docs/security/SECURITY_ASSESSMENT_2027.md`)

| Severity | Finding |
|---|---|
| High | Password reset generates a token but sends no email unless SMTP is configured. Account recovery is inert in the default deployment. |
| High | M-Pesa callback is unsigned at the edge; protection depends on server-side status verification. Acceptable only with the documented allowlist. |
| Medium | Rate limiting is in-process (Bucket4j). Multi-instance deployments get per-instance limits. Redis is available but unused. |
| Medium | 1 critical transitive advisory (`cross-spawn`, GHSA-ghv9-86vm-4v8m) in build tooling. |
| Medium | Dev profile contains fallback JWT and AI secrets. Safe only because prod fails fast without real values. |
| Low | No `LICENSE` file and no third-party licence inventory in the repository. |
| Verified good | No tracked `.env`, keystore or PEM; AI service fails closed; CSRF double-submit enforced; tenancy checks on messaging, classes, guardians; guardian revocation effective without re-login. |

---

## 7. Test status (executed 2026-12-13)

| Suite | Result |
|---|---|
| Backend `./gradlew test --no-daemon` | **433 passed, 0 failed, 0 skipped** (66 result files), exit 0 |
| Frontend `tsc --noEmit` | exit 0 |
| Frontend Vitest | see `docs/engineering/TEST_EVIDENCE.md` — result is not green in this run; cause recorded there |
| Frontend `next build --webpack` | see `TEST_EVIDENCE.md` |
| AI pytest | **not run** — needs a venv install and a live uvicorn on :8000 |
| Playwright E2E | **not run** — needs browsers plus backend and frontend servers |
| PostgreSQL 16 migration gate | **not run** — no PostgreSQL 16 instance available on this host |

Historical claims (433 backend, 101 frontend, 603 AI, 21/21 migrations on PG 15) are inherited until
re-run. Do not quote them as current.

---

## 8. Deployment status

| Target | Evidence | Status |
|---|---|---|
| Render (backend) | `render.yaml` present, `SPRING_PROFILES_ACTIVE: prod`, keep-alive cron defined | Configured, **never deployed from this tree in this audit** |
| Netlify (frontend) | `@netlify/plugin-nextjs`, build script defined | Configured, not deployed |
| AI service | `ai-elewa/Dockerfile`, `docker-compose.yml` | Configured, not deployed |
| Compose (dev/TLS) | `docker-compose.yml`, `docker-compose.tls.yml` | Not run (Docker daemon unavailable) |
| Staging host | `staging.elekeza.app` | **Unreachable** (curl 000, 2026-12-12) |
| Production domain | `elekeza.app/api/health` | **404** |
| GitHub CI | `.github/workflows/ci.yml` | Present; job status not verified |
| GitLab CI | `.gitlab-ci.yml` | Orphaned |

There is **no reachable deployment** of Elekeza today. Any claim of a live site is unsupported.

---

## 9. Preservation risks

1. **297 uncommitted entries have no owner record.** The deletions are coherent (documentation
   consolidation) but they are not committed, so a `git checkout .` would silently restore 266 files
   and a `git clean -fd` would delete the 7 new consolidated docs and the root README. Freeze the
   tree until the consolidation is committed on a branch.
2. **Unique content in deleted files.** Spot-checked against HEAD; these are not fully represented in
   the 7-doc set:
   - `docs/PAYMENT-EDGE-ALLOWLIST-OPERATIONS.md` (112 lines) — callback allowlist runbook.
   - `docs/PAYMENT-DARAJA-SANDBOX-VERIFICATION.md` (188 lines) — what was actually tested with Daraja.
   - `docs/GOVERNANCE-DECISION-REGISTER.md` (122 lines) — decision log with dates and owners.
   - `docs/AI_ARCHITECTURE.md` (70 lines) — pipeline detail, partly covered by `docs/ARCHITECTURE.md`.
   - `docs/EL-NEW-02_DESIGN.md` (67 lines) — design of the messaging fix (now implemented).
   **Restore the first three** into `docs/operations/` before committing the consolidation.
3. **`README.md` is untracked.** The main entry point of the repository exists only in the working
   tree.
4. **`V2__seed_demo.sql` contains demo passwords.** It is gated in prod but must never be enabled on
   a customer database.
5. **No licence file.** Ownership and IP are undocumented in the repository (see the commercial pack).

---

## 10. Recommended cleanup (items, not actions taken)

Ordered, each with its verification:

1. **Freeze and commit the consolidation on a branch** — commit the 266 deletions with the 7 docs and
   the README, after restoring the three payment/governance documents. Verify: `git status` clean.
2. **Remove debug residue from the AI service** — `*.log`, `repomix-ai.xml`, `config.py.before-qwen.ps1`.
   Verify: `git ls-files ai-elewa | grep -E '\.log$|repomix|before-qwen'` returns nothing.
3. **Delete or archive `.gitlab-ci.yml`** after confirming `.github/workflows/ci.yml` covers backend,
   frontend, AI and E2E. Verify: CI run on the consolidation branch.
4. **Fix the `.gitignore` for all three services** — confirm `backend/build/`, `frontend/.next/`,
   `frontend/out/`, `ai-elewa/{.venv,venv,__pycache__}/`, `artifacts/*.json` are ignored.
   Verify: `git status --ignored` shows them ignored, not untracked.
5. **Remove Redis from compose and Render until it is used**, or implement it for rate limiting and
   cache. Verify: no `redis` service in the deployment manifests, or a code path that uses it.
6. **Correct the roadmap and feature matrix** for EL-NEW-02 and EL-F-007. Verify: no "open" marker
   for either item.
7. **Consolidate the duplicate analytics controllers** after mapping both route sets. Verify: route
   snapshot before/after differs only by the removed routes.
8. **Add `server.port: ${PORT:8080}`** so Render's `PORT` contract is honoured. Verify: boot with
   `PORT=8097` binds 8097.
9. **Add a third-party licence inventory** (`docs/commercial/THIRD_PARTY_LICENCES.md`).
10. **Retire `elekeza-final-journey-audit/`** into `docs/audit/` or delete after owner review.

Nothing above was performed. Phase B requires owner authorisation because it touches 297 uncommitted
entries whose ownership is not recorded in the repository.
