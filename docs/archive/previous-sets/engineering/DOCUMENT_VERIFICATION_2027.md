# DOCUMENT VERIFICATION — 2026-12-13 SPRINT

**Purpose:** test the delivered 2027 documents against the source code, the test suites and the
financial model. Every claim below was re-checked. Where a claim was wrong, the correction is here
and in the source document.

**Tree:** `consolidation/2026-11-19` @ `6247791`, plus 303 uncommitted entries.
**Method:** source search, fresh test runs, PostgreSQL 16.9 run, real-browser runs, jsdom run of the
model. No source file was edited. Nothing was committed.

## 1. Verdict on the document set

| Area | Verdict |
|---|---|
| Feature claims (messaging, class creation, password reset) | **Accurate** |
| Security file:line references | **Accurate** (9 of 9 checked) |
| Test counts | **Accurate and reproduced** |
| Financial model formulas and outputs | **Accurate**; one label corrected in the business plan |
| AI test claim ("603 passed") | **Misleading**: 31 of the 603 need a running service, and fail without one |
| Repository inventory (243 Kotlin files, 237 routes, 21 migrations, 62 pages) | **Accurate** |
| "No browser journey run" | **True when written; now superseded** (52 browser tests pass) |
| "PostgreSQL 16 never exercised" | **True when written; now closed** (21/21 on PG16.9) |

## 2. Claims re-checked against code

| # | Claim | Source | Result |
|---|---|---|---|
| 1 | Messaging is recipient-addressed, sender recorded, both inboxes | `notification/MessageController.kt:79-82,141-147`, `NotificationService.kt:54`, `V17__messaging_sender.sql` | **True** |
| 2 | Class creation exists with 409 on duplicate and audit row | `attendance/ClassManagementController.kt:104-108`; audit line `CLASS_CREATED` seen in the PG16 log | **True** |
| 3 | Password reset creates a token; no mail leaves without SMTP | `auth/AuthService.kt:78,116`, `AuthController.kt:84,93`; provider defaults to `mock` in `application.yaml` | **True** |
| 4 | Redis is deployed but unused | 1 hit in backend source, a comment in `LoginRateLimiter.kt:21` | **True** |
| 5 | `PORT` is ignored | No `server.port` in `application.yaml` or `application-prod.yaml` | **True** |
| 6 | 62 frontend pages | `find frontend/src/app -name page.tsx` = 62 | **True** |
| 7 | Accessibility gate is a CI comment, not a job | `.github/workflows/ci.yml:9` is commented out | **True** |
| 8 | Fallback secrets at named lines | dev `:35`, `:44`; docker `:46`; prod `:38`, `:54`; `MPESA_MODE` prod `:83` | **True, all 9 references** |
| 9 | AI service has 0 first-party `TODO`/`FIXME` | 0 matches in `ai-elewa/**/*.py` | **True** |
| 10 | Financial outputs (revenue, MRR, net cash, break-even, payback) | jsdom run of `financial-model.html`, all three presets | **True, every figure matched** |

## 3. Corrections made

### 3.1 Business plan unit economics (corrected)
§6 called 8,800 "revenue per school per month". In the model, 8,800 is **contribution**
(10,000 revenue − 1,200 service cost). The LTV, CAC payback and LTV:CAC figures were right because
they used contribution; only the label was wrong. The table now reads: revenue 10,000, service cost
1,200, contribution 8,800.

### 3.2 AI test count (corrected)
`AI_SERVICE_ASSESSMENT.md` §7 repeats "603 passed, 58 deselected". Measured today:

| Run | Result |
|---|---|
| Offline suite (`-m "not live and not live_full"`) | **572 passed, 31 failed**, 175 s |
| The 31 failures, with uvicorn on :8000 | **31 passed**, 66 s |
| Combined | **603 passed**, 58 `live_full` deselected |

All 31 failures are in `tests/test_edge_cases.py`. They call `http://localhost:8000` directly and
carry **no `live` marker**, so a plain `pytest` is red unless the service is running. This confirms
D-2027-08 and raises it from "a few unmarked tests" to **31 tests**. The fix is a `live` marker or a
`TestClient`, not a product change. The historical 603 figure is right only with a live service.

### 3.3 Stale comment inside a migration
`db/migration/V2__seed_demo.sql` header says the default and dev profiles seed demo data **ON**.
The live configuration defaults `demoSeedEnabled` to **FALSE** (`application.yaml`) and dev seeds
through `DataInitializer`, not Flyway. The comment is stale. The migration was not edited: a
checksum change would force `flyway repair` on existing databases.

### 3.4 Founder report statements now superseded
- "42 defined, 0 run" → 52 browser tests now pass; see `JOURNEY_ACCEPTANCE_MATRIX.md`.
- "PostgreSQL 16 has never been exercised" → closed today; see `TEST_EVIDENCE.md`.
- "No journey is accepted end to end in this pass" → 12 role journeys now have executed evidence.

## 4. Claims that remain unverified, and why

| Claim | Why it cannot be verified here |
|---|---|
| Live AI output quality | No provider key; only the failure path was proven |
| Live M-Pesa | No Daraja credentials; mock only |
| SMS and email delivery | No provider credentials; no SMTP host |
| Cloudflare R2 storage | No credentials; local fallback in use |
| Deployment behaviour | No reachable host (`staging.elekeza.app` curl 000) |
| KICD approval, ODPC registration | External processes |
| WCAG 2.1 AA conformance | 7 automated axe screens pass; that is not a conformance audit |
| KSh 10,000 price acceptance | No customer conversation has happened |

## 5. New findings from this sprint

| ID | Severity | Finding |
|---|---|---|
| V-01 | P3 | AI provider auth failure returns `error_code=SCHEMA_INVALID` with `retried=true`. The learner message is safe, but monitoring would classify a credential fault as a schema fault. Add `PROVIDER_ERROR`. |
| V-02 | P3 | `V2__seed_demo.sql` header comment contradicts the live default (see 3.3). |
| V-03 | P2 | Four source files carry uncommitted changes (`InstitutionService.kt`, `TeacherController.kt`, `application-prod.yaml`, 2 frontend files). The 2027 documents call the tree "docs only". The behaviour tested today includes those changes; they are not committed anywhere. |
| V-04 | P3 | `npm audit` (saved 2026-12-12) reports 1 critical (`cross-spawn`, Windows command injection) and 1 high (`tar`). Both are in build tooling, not runtime. Not re-run; no network install was made. |
| V-05 | P3 | The host had about 1.9 GB free disk space. One Playwright server log wrote `There is not enough space on the disk. (os error 112)`. Tests passed, but builds and browser runs are at risk. |

## 6. What was executed for this verification

```
backend:  ./gradlew test --no-daemon --rerun-tasks          433 / 0 / 0, 12m 01s
frontend: npx tsc --noEmit                                   exit 0
          npx vitest run                                     101 / 101, 14 files
model:    node harness on financial-model.html (jsdom)       3 presets, all KPIs matched
pg16:     PostgreSQL 16.9, 21 migrations, prod profile boot  all green
ai:       pytest offline / with uvicorn / fail-closed probes 572 / 31 / 603
browser:  npx playwright test (9 spec files, chromium)       52 / 52 passed
```
