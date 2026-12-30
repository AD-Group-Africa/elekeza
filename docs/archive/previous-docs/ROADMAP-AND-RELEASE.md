# Elekeza — ROADMAP & RELEASE

> **Authoritative roadmap and release-readiness reference.** Maintained set: see the root
> [`README.md`](../README.md).

## 1. Release status

**DEMO-READY locally — not approved for pilot or production.**

**Classification:** feature-complete, integration pending. The code, database migrations and
local browser journeys are verified; the external integrations (SMTP, AI provider, SMS, R2, Daraja),
a live host with TLS, PostgreSQL 16+, backups with a restore drill, and child-data legal review are
not verified.

**NO-GO for pilot or production** until those gates are met and the founder approves a re-scored
readiness result.

## 2. Product milestones

| Milestone | Target | State |
|---|---|---|
| v0.1.0 pilot | 2026-09 | Pilot release tag `v0.1.0-pilot-r2` (commit `b139b8e`); GO for controlled pilot |
| v0.2.0 launch | 2026-11-30 | Owner decision lock: M-Pesa sandbox now, live on written authorisation; push `main`; deploy Render+Netlify; AI open-weights (Groq / Cerebras / Google) + paid on revenue |
| Next | Q1 2027 | Exams/CBT, marketplace, government portal, therapist portal, subscriptions engine, device MDM |

## 3. Completed work supported by evidence

- Backend suite green: **492/492, 0 failed/errors/skipped** (2026-12-30, forced execution).
- Frontend: `tsc` clean, Vitest **101/101**, production build **PASS** — 61 pages (2026-12-30).
- AI service: **574 passed, 58 deselected** offline (2026-12-30); live-provider tests remain
  deselected.
- Playwright browser suite: **52 passed, 1 flaky** — the single retry was caused by a disk-full
  trace write, not a product assertion (2026-12-30).
- Fresh-DB migration gate: Flyway V1–V23 on **PostgreSQL 15.17** + Hibernate validate + prod-profile
  boot (2026-12-19). PostgreSQL 16+ was not re-run in this pass.
- Backup / restore drill: **PASSED** (2026-12-19, PG 15.17).
- Staging gate: **PASSED** (2026-12-19).
- Security: P0 AI fail-open **FIXED + live-verified fail-closed** (2026-10-03); backend AI secret
  fail-fast; 401/403/429/CSRF/IDOR matrices; zero 500s.
- UX / accessibility closure (2026-10-03): Elekeza Assist, mobile bottom nav, guardian Today home,
  responsive sweep 320–1440, logout-overlap fix, colour-contrast audit.

## 4. Current development status

- Branch `consolidation/2026-11-19` (HEAD `6247791`); ahead of `origin/consolidation/2026-11-19` by 8
  commits; no push performed without owner approval.
- Working tree: the consolidation and Phase II–IV work were preserved, reviewed and committed for
  delivery on branch `consolidation/2026-11-19` (see `ELEKEZA_FINAL_DELIVERY_REPORT_2026-12-30.md`).
- Backend migrations through **V23** (SMS delivery, storage, AI usage, platform admin); V22 learner
  grade level; feature flags V19; privacy module V21; deadline county scope V20; messaging sender V17.
- Frontend feature folders: accessibility, account, admin, assignments, attendance, auth, calendar,
  classes, curriculum, devices, exams, finance, guardian, learner, learners, lessons, messaging,
  notifications, privacy, quiz, teacher, tutor, waitlist.

## 5. Outstanding engineering work

| ID | Item | Severity | State |
|---|---|---|---|
| EL-NEW-02 | Guardian/teacher messages stored sender-only | P1 | **Fixed** — recipient-addressed with sender recorded; in-app delivery tested. External delivery remains mock-only |
| EL-F-007 | Class creation (seed-only classes) | P2 | **Fixed** — creation + enrolment endpoints and UI; tenant-scoped and tested |
| IMP-01 | CSV import discarded grade/guardian fields; invalid SNE silently became NONE | P1 | **Fixed** — validation + persistence + 13 regression tests (2026-12-14) |
| AI r3 | Release authorization to ship the (fixed + verified) fail-closed AI auth fix | release gate | Pending owner authorization |
| AI | Real provider key (Groq / Cerebras / Google) | external | Pending operator credential |
| FE | Automated axe / WCAG CI suite | P2 | Pending (manual checks done this closure) |
| FE | Structured auth / integration failure logging | P1 | Pending before revenue |
| FE | Offline preference-write sync queue | PM | Pending |
| FE | Personal notes capability | feature | **Not present** — required for tonight's personal-use workflow (§Phase 3) |

## 6. Release acceptance criteria and gates

**Security gates:** AI fail-closed verified live; backend secret fail-fast; 401/403/429/CSRF/IDOR
matrices green; zero 500s; no secrets committed; demo seed off in prod.

**Accessibility gates:** WCAG 2.1 AA-oriented controls verified; real-user AT validation = pilot
deliverable; automated axe CI suite pending.

**Release readiness gates (scripts):** backend suite, frontend typecheck + unit + build, E2E journeys,
AI suite, migration-from-zero, backup/restore drill, staging gate.

## 7. Institutional pilot requirements

- Pilot host + domain + DNS + TLS.
- Pilot credentials generated on host.
- Pilot school agreement, licensed curriculum content, device procurement / MDM (Phase 7).
- Off-site backup storage + drill schedule at hosting layer.

## 8. Production deployment requirements

- Real PostgreSQL (managed) + backups.
- Production secrets injection; `SECURE_COOKIES=true`; `DEMO_SEED_ENABLED` unset.
- TLS termination at nginx; M-Pesa callback over public HTTPS; edge signature verification.
- Groq / Daraja / SMTP / Africa's Talking / R2 credentials.
- Keep-alive cron mandatory (starter tier sleeps → tutor appears broken on first request).

## 9. Risks and dependencies

| Risk | Severity | Mitigation |
|---|---|---|
| Real AI provider key missing | external | deterministic mock verified; fail-closed; r3 authorization pending |
| Real M-Pesa credentials missing | external | honest mock chain verified; sandbox acceptance test required before sign-off |
| Real host / TLS missing | external | compose TLS dry-run verified (6/6 healthy, HTTPS 200, HTTP→HTTPS 301) |
| Accessibility real-user validation missing | process | pilot deliverable #1; do not claim conformance |
| Redis not consumed by backend | known | fine for pilot; before multi-instance |

## 10. Roadmap

**Short (before pilot):** obtain AI r3 authorization and re-verify on a real AI provider; provision
pilot host/credentials; add automated axe CI suite; structured security logging; supply the learner
dataset with provenance (or keep the claim withdrawn); re-run the PostgreSQL gate on the deployment
version.

**Medium (pilot #2 → launch):** implement personal notes capability; activate real M-Pesa sandbox;
real email/SMS/storage delivery; device MDM; real-user AT validation.

**Long (post-launch):** exams/CBT, marketplace, government portal, therapist portal, subscriptions
engine, predictive analytics, multi-instance scaling, full CSP, per-learner deletion workflow, offline
write sync queue, WCAG 2.2 formal audit, switch-access / alternative-input testing.

## 11. Release evidence index

- `release-evidence/` — release readiness evidence (database, deployment checklist, e2e results,
  integration matrix, pilot acceptance, runbook, security results, system map).
- `e2e-evidence/` — E2E screenshots / videos / logs / DB verifications, network/console logs.
- Historical audit / release evidence — retained in Git history on branch `consolidation/2026-11-19`
  (docs consolidation removed superseded copies from the active tree).
