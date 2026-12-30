# FINAL RELEASE-READINESS ASSESSMENT

**Date:** 2026-12-13, second pass (validation sprint) · **Tree:** `6247791` + 303 uncommitted entries
**Supersedes:** the first-pass assessment of the same date (no browser, no PG16, no AI run).

## 1. The five classifications, earned independently

| Classification | Verdict | Why |
|---|---|---|
| Development-ready | **PASS** | Builds and tests green; 21 migrations proven on PostgreSQL 16.9; clear module boundaries |
| Demo-ready | **PASS** | 52 browser tests pass across four roles; 433 backend tests, `tsc`, 101 frontend tests pass; PG16 boot on the prod profile |
| Pilot-ready | **FAIL** | No reachable host, no SMTP, no signed DPA/DPIA/ODPC registration, no backup drill, no monitoring |
| Production-ready | **FAIL** | All pilot gaps, plus no live payments, no per-learner erasure, no malware scanning, per-instance rate limits |
| Commercially ready | **FAIL** | No signed agreement, no customer, no licence file, no support process, price untested |

**Overall: DEMO-READY. Not pilot-ready.** The reason is now narrow and operational, not technical.

## 2. Gate table

| Gate | Result | Evidence |
|---|---|---|
| Backend tests | PASS | 433 / 0 / 0, forced rebuild, 12m 01s, 2026-12-13 |
| Frontend typecheck | PASS | exit 0 |
| Frontend unit | PASS | 101 / 101, 14 files |
| Frontend build | PASS | `next build --webpack`, exit 0, 61 static pages |
| PostgreSQL 16 migrations | **PASS** | 16.9, clean cluster, 21/21, 0 failed |
| Schema validation | **PASS** | Hibernate `validate` on PG16, prod profile |
| Seed isolation | **PASS** | 0 institutions, 0 users after migration with seeding off |
| Demo-seed guard | **PASS** | Unsafe boot refused with an explicit message |
| Critical workflows on PG16 | **PASS** | 11/11 HTTP checks: register, login, class, 409, 404, 401, 403 |
| Browser journeys | **PASS (partial coverage)** | 52 / 52 tests; 13 journeys PASS, 12 PARTIAL, 17 NOT RUN |
| AI offline suite | **PASS with caveat** | 572 passed; 31 unmarked live tests fail without a server (603 with it) |
| AI fail-closed | **PASS** | `/docs` 401, `/ai/simplify/text` 401 without key |
| AI provider failure | **PASS with caveat** | HTTP 422, safe learner message, no fabricated lesson; error code mislabelled |
| AI positive path | **NOT RUN** | No provider key |
| Deploy | **FAIL** | No reachable host |
| Account recovery | **FAIL** | No SMTP |
| Child-data compliance | **FAIL** | ODPC, DPIA, DPA absent |
| Live payments | **NOT RUN** | No Daraja credentials |
| Backups | **UNVERIFIED** | No restore drill |
| Monitoring | **FAIL** | No sink, no alerts |
| Accessibility conformance | **PARTIAL** | 7 axe screens pass; not a WCAG audit, no CI job |
| Dependency audit | **OPEN** | 1 critical and 1 high advisory in build tooling (saved 2026-12-12) |

## 3. What this sprint established

- PostgreSQL 16 compatibility is no longer a risk; it is measured.
- The product runs in a real browser for learner, guardian, teacher, school administrator and
  platform administrator screens. 52 tests, 0 failures.
- Two features that earlier documents called open (messaging recipients, class creation) are proven
  in code and, for messaging, in a real browser round-trip.
- The financial model reproduces every figure in the founder report exactly.
- One business-plan label was wrong (contribution presented as revenue) and is corrected.
- The AI "603 passed" claim hides 31 tests that need a running service; that is now documented.

## 4. What did not change

No source file, migration, test, or configuration was edited. Nothing was committed, pushed,
deployed, reset or deleted. The 303 uncommitted entries are untouched.

## 5. Shortest path to PILOT-READY

| Step | Owner | Time | Why it is a gate |
|---|---|---|---|
| 1. Deploy backend, frontend and AI to a pilot host | founder + engineering | 1 day | No URL, no pilot |
| 2. Configure SMTP and prove one password reset | founder | 3 h | Every pilot hits a forgotten password |
| 3. Backups plus one restore drill | engineering | 2 h | Data loss ends the relationship |
| 4. Sign the DPA and school agreement; register with ODPC | founder + counsel | 1–3 weeks | Lawful child-data processing |
| 5. Close the 17 unrun browser journeys that matter (T4, A4, A6, A7, P5, P6) | engineering | 1–2 days | Onboarding and support paths |
| 6. Commit the source changes and the documentation | founder | 1 h | The tested tree exists in no commit |

Steps 1–3 and 5 are about two working days of engineering once the host exists. Step 4 controls the
calendar.

## 6. Shortest path to PRODUCTION-READY

Pilot gates, plus:

- per-learner erasure (2–3 days)
- live M-Pesa with the callback allowlist (2–3 days after credentials)
- monitoring and alerts (1 day)
- malware scanning (1 day)
- shared rate limiting (1 day)
- accessibility gate in CI (1 day)
- incident response rehearsal (1 day)
- AI cost cap and a provider-error code (2 days)

**Roughly 2–3 weeks of engineering after the external dependencies land.**

## 7. Honest summary

The code is better than the first-pass documents said. The database layer is proven on the target
major version. The browser layer works for the five roles on the paths tested. What remains between
here and a paying school is a host, mail, a signed DPA, backups, and about a dozen tested journeys
that no one has run — not features, and not another audit.
