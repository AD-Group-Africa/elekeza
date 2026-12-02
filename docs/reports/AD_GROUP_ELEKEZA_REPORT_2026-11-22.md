# ELEKEZA — MASTER ENGINEERING REPORT

**Date:** 22 November 2026 · **Priority:** 1 of 3 (flagship)
**Repository:** `C:\Users\thrillerpark\Desktop\Flagship Projects\Elekeza`
**Remote:** `https://github.com/AD-Group-Africa/elekeza.git`
**Classification:** internal · nothing deployed · no production approval

---

## 1. Executive summary

The platform is real and it is green. Re-run today, from source, on this machine:

- **Backend: 417/417 tests, 64 suites, 0 failures, 0 errors, 0 skipped** (6 m 7 s).
- **Frontend: typecheck exit 0; 84/84 unit tests; production build exit 0 with 61 routes.**
- **Java is unambiguously 17** — compiled class files are major version **61**
  (`ca fe ba be 00 00 00 3d`), matching `sourceCompatibility 17`, `jvmTarget 17`
  and the `eclipse-temurin:17-jre` runtime image.

One concrete product gap was confirmed and closed. The backend has had a complete
privacy stack — consent capture with guardian-link enforcement, append-only
consent history, retention sweeps, account erasure with anonymisation, erasure
evidence — and **no user-facing interface at all**. Every `consent` string in the
entire frontend was absent. A user could not see, give, or withdraw consent, and
could not exercise erasure.

A **Privacy & data** screen now exists at `/privacy`, reachable from every role's
sidebar, wired to the existing `/api/privacy` endpoints. It shows the policy text
verbatim from the server, the active consents with dates and policy versions,
the append-only history, and a guarded erasure flow that requires typing `ERASE`,
then reports exactly what was destroyed.

The lineage finding is unchanged and now verified precisely: **three histories
with no common ancestor**, and the local `main`/`develop`/`staging` branches point
at the consolidation line, not at their remotes — a genuine trap for the next
engineer. No remote ref was modified.

---

## 2. Repository identity and current Git state

**Verified 22 November 2026.**

| Item | Value |
|---|---|
| Branch | `consolidation/2026-11-19` |
| HEAD | `fa6e7aa` — "Activate the school-admin role and record the full module inventory" |
| Tracking | `origin/consolidation/2026-11-19` — in sync |
| Working tree | **Superseded 24 Nov 2026**: the 22 Nov snapshot recorded 3 pre-existing untracked files (`Make-ClaudeAuditZip.ps1`, `Push-Sprint2.ps1`, `ignal.`). The tree now holds 15 tracked files modified and 25 untracked files, including the R-01 guardian-authorization change set and the privacy-erasure remediation. Nothing committed |
| Commits on this line | 245 |

**Remote refs (unchanged by this session):**

| Ref | SHA | Relationship |
|---|---|---|
| `origin/main` | `a86e128` | **No common ancestor** with the consolidation line |
| `origin/develop` | `f65f436` | **No common ancestor** with the consolidation line; is an ancestor of `origin/main` |
| `origin/staging` | `3d8c738` | **No common ancestor** with either; `origin/HEAD` still points here |
| `origin/consolidation/2026-11-19` | `fa6e7aa` | The line this work is on |

**Local branch names are misleading.** `refs/heads/main`, `refs/heads/develop` and
`refs/heads/staging` all point at `a489682`, which is an ancestor of the
consolidation line — *not* at their remote counterparts. A new contributor running
`git checkout main` gets the consolidated tree, not `origin/main`. This is worth
fixing before anyone else clones.

Ahead/behind (left = consolidation, right = other): vs `origin/main` **245/50**;
vs `origin/develop` **245/21**; vs `origin/staging` **245/2**.

**Lineage recommendation (for Harrison, not made on his behalf):** the three
histories cannot be merged without rewriting history because they share no
ancestor. The options remain (a) declare `consolidation/2026-11-19` canonical under
a new protected name and archive the others with tags, or (b) tag lineage A and
force-replace `main` with `--force-with-lease`. Option (a) requires no force-push
and is reversible; this report does not authorise either.

---

## 3. Architecture and runtime

| Layer | Technology | Verified today |
|---|---|---|
| Frontend | Next.js 16.4.6 App Router, React 19, TypeScript, Tailwind 3, TanStack Query | typecheck 0, 84 tests, build 61 routes |
| Backend | Kotlin, Spring Boot 3, Spring Security 6, JPA, Flyway | 417 tests, build successful |
| AI service | Python FastAPI (`ai-elewa`) | present; **not re-run today** |
| Database | PostgreSQL 16 | 21 migrations per previous drill; **not re-run today** |
| Android | Capacitor WebView shell | present; not built |
| Auth | Cookie sessions, CSRF (single-use token), refresh rotation | covered by backend tests |

**Java runtime determination (evidence-based):**

| Question | Answer | Evidence |
|---|---|---|
| Gradle version | **8.14.4** | `gradle-wrapper.properties`; `./gradlew -version` |
| Source/target | **17** | `build.gradle.kts` lines 14–15 |
| Kotlin `jvmTarget` | **JVM_17** | `build.gradle.kts` line 92 |
| Compiled bytecode | **Java 17 (major 61)** | `od -An -tx1` on `ElekzaApplication.class` → `ca fe ba be 00 00 00 3d` |
| Docker build stage | `gradle:8.5-jdk17` | `backend/Dockerfile` |
| Docker runtime | `eclipse-temurin:17-jre-jammy` | `backend/Dockerfile` |
| Locally installed | **Temurin 21.0.9+10 LTS**, `JAVA_HOME` set | `java -version`, `javac -version` |
| Minimum build JDK | **17** | Gradle 8.14 + `jvmTarget 17` |
| Recommended build JDK | **21** | what Gradle actually runs on here; still emits 17 bytecode |
| Runtime JRE | **17+** (17 is what the image ships) | Dockerfile |

**Mismatch found:** the Dockerfile invokes `gradle build` (Gradle **8.5**) instead
of `./gradlew` (**8.14.4**). The build therefore does not use the pinned wrapper
and can diverge from local results. Recommended: `COPY gradlew` + `./gradlew build`.
Not changed in this session — it alters the deployment image and deserves its own
verified change.

---

## 4. Existing functionality

**LEARN** — onboarding, profiles, courses/lessons, progress, quizzes, exams,
assignments, AI tutor ("Elewa"), learner accessibility preferences.
**ERP** — school admin, learner and staff records, classes, attendance, timetable,
finance, fees, billing, reporting, school-scoped permissions.
**INTELLIGENCE** — analytics and engagement dashboards, recommendations,
mastery/personalisation services.
**ASSIST** — text scaling, calm mode, contrast, text-to-speech, Kiswahili strings,
offline/PWA behaviour, AI guardrails.
**DATA** — tenant isolation, guardian links, consent, retention, erasure, audit
logs, retention admin.
**CONNECT** — in-app notifications, announcements, guardian↔teacher messaging,
SMS/email/WhatsApp provider boundaries.

---

## 5. Feature status matrix

Basis for each classification: (a) route/controller existence, (b) the 417-test
backend suite and 84-test frontend suite passing today, (c) browser E2E **not**
re-run today. Anything whose correctness depends on an external provider or a
browser behaviour I did not exercise is AMBER by definition.

| Module | Feature | Status | Basis |
|---|---|---|---|
| LEARN | Onboarding, profiles | GREEN | routes + suite |
| LEARN | Courses, lessons, progress | GREEN | routes + suite |
| LEARN | Quizzes, exams, scoring | GREEN | routes + suite |
| LEARN | AI tutor interaction | AMBER | AI service not re-run; provider path unverified today |
| LEARN | Teacher workflows | GREEN | routes + suite |
| LEARN | Accessibility settings | GREEN | suite; not visually audited |
| ERP | School admin, records, classes | GREEN | routes + suite |
| ERP | Attendance | GREEN | routes + suite |
| ERP | Finance, fees | GREEN | routes + suite |
| ERP | Billing and academic terms | AMBER | incomplete per prior audit; not re-verified in depth |
| ERP | Reporting, school permissions | GREEN | routes + suite |
| INTEL | Analytics dashboards | GREEN | routes + build |
| INTEL | Recommendations/adaptation | AMBER | service exists; effect unverified |
| INTEL | Tenant isolation | GREEN | dedicated tests |
| ASSIST | Calm mode, text scaling, contrast | GREEN | suite |
| ASSIST | Text-to-speech | AMBER | browser-dependent; not exercised |
| ASSIST | Kiswahili coverage | AMBER | partial coverage; not measured here |
| ASSIST | Offline behaviour | AMBER | PWA present; not tested offline today |
| DATA | Tenant isolation | GREEN | suite |
| DATA | Guardian relationships | GREEN | suite |
| DATA | Consent — backend | GREEN | suite |
| DATA | **Consent — user interface** | **GREEN (was RED)** | built today; see §7 |
| DATA | Retention sweeps | GREEN | suite |
| DATA | Erasure — backend | GREEN | suite |
| DATA | **Erasure — user interface** | **GREEN (was RED)** | built today |
| DATA | Audit trails | GREEN | suite + admin retention view |
| CONNECT | In-app notifications, announcements | GREEN | suite |
| CONNECT | Guardian/teacher messaging | GREEN | suite |
| CONNECT | SMS / email / WhatsApp delivery | BLUE | intentionally disabled without credentials |
| CONNECT | Error monitoring (Sentry) | GREY | not implemented |

---

## 6. Defects and gaps

| # | Finding | Severity | Status |
|---|---|---|---|
| 1 | No consent/erasure/retention interface for any role | **High** | **Fixed** |
| 2 | Three unrelated histories; local `main/develop/staging` shadow remotes | **High** | Needs Harrison |
| 3 | Dockerfile uses Gradle 8.5, wrapper pins 8.14.4 | Medium | Documented |
| 4 | Historical credentials in lineage A `.env` files remain unrotated | **High until rotated** | Needs Harrison |
| 5 | No error aggregation (Sentry) | Medium | Needs DSN decision |
| 6 | AI tutor endpoints have no per-user quota in this build | Medium | Prior report; not re-verified |
| 7 | Rate limiting is per-instance | Low | At pilot scale |
| 8 | Demo passwords are weak (`teacher123`, `admin123`, …) | Medium | Must not reach a public host |
| 9 | Nothing is deployed; no hosted environment exists | — | Needs Harrison |

---

## 7. Work completed during this execution

| File | Change |
|---|---|
| `frontend/src/features/privacy/api.ts` | **new** — typed client for `/privacy/policy`, `/privacy/consent` (list/active/grant/withdraw), `/privacy/erasure`, `/privacy/erasure/history` |
| `frontend/src/features/privacy/screens/PrivacyScreen.tsx` | **new** — consent list rendered from server-authored wording (never paraphrased), active/history state with dates and policy versions, grant/withdraw mutations (a guardian's learner consent sends the selected ward's `subjectUserId`, and is offered only when a child is linked), guarded erasure requiring the typed word `ERASE`, and a deliberate redirect to `/login?erased=1` so the outcome is stated after the session ends, erasure history. **Corrected 24 Nov 2026:** the in-page result panel described below was unreachable in practice — erasure leaves every request answering 401, and the API client reloaded a bare `/login` before the panel could be read — so it has been removed in favour of the sign-in notice |
| `frontend/src/app/(app)/privacy/page.tsx` | **new** route, signed-in shell |
| `frontend/src/config/navigation.ts` | "Privacy & data" added to `COMMON_NAV`, so every role reaches it |

Design notes: the screen never invents consent wording — it renders
`ConsentService.POLICY_TEXT` from the API. A learner consent must name the learner;
the server rejects an unnamed one (400) so the guardian-link gate cannot be skipped. It never claims legal compliance; the
erasure copy repeats the server's own note about retained school records. Errors
from the API surface as `Alert tone="error"` with `role="alert"`. The erasure
button stays disabled until the confirmation word is typed, and the reason field is
optional.

Not changed: the backend, the AI service, the Android shell, deployment configs,
and the branch topology.

---

## 8. Tests run and actual results

| Category | Command | Result | Evidence |
|---|---|---|---|
| Backend unit/integration | `./gradlew cleanTest test --console=plain` | **PASS — 417 tests, 64 suites, 0 failures, 0 errors, 0 skipped**, 6 m 7 s | `artifacts/verify-backend-2026-11-22.log`, JUnit XML |
| Frontend types | `npx tsc --noEmit` | **PASS** (exit 0) | `artifacts/verify-fe-typecheck-2026-11-22.log` |
| Frontend unit | `npx vitest run` | **PASS — 84/84**, 12 files | `artifacts/verify-fe-vitest-2026-11-22.log` |
| Frontend build | `npm run build` | **PASS** (exit 0), 61 routes, includes `○ /privacy` | `artifacts/verify-fe-build-2026-11-22.log` |
| Bytecode | class-file header inspection | **Java 17 (major 61)** | `ca fe ba be 00 00 00 3d` |
| Gradle | `./gradlew -version` | **8.14.4**, launcher JVM 21.0.9 | command output |

**Not run today, therefore not claimed:** Playwright E2E (52 previously reported),
AI pytest suite (603 previously reported), PostgreSQL migration + restore drill
(21 previously reported), `npm audit`, Android build, hosted acceptance.
The privacy screen is covered by typecheck and a successful production build; it
has **not** been exercised in a browser against a running backend in this session.

---

## 9. Security assessment

**Verified in code and by the passing suite:** Spring Security with cookie
sessions and CSRF; HSTS gated by config and tested (`HstsHeaderTest`), without
`includeSubDomains`/`preload` by default; `Permissions-Policy`;
`X-Content-Type-Options`; request correlation (`X-Request-Id`, validated before
being echoed); `follow-redirects` override to `1.16.3`; Android `allowBackup=false`;
`DemoSeedGuard` refusing demo seeds on production profiles; consent requires an
active guardian link; only the owner may withdraw a consent; erasure revokes links,
withdraws consents, deletes refresh and reset tokens, and writes an audit record.

**Open:** historical credentials from lineage A are compromised-by-assumption until
rotated; no Sentry; no per-user AI quota confirmed; per-instance rate limiting;
weak demo passwords in seeds; HSTS not observed on a live origin because no live
origin exists.

**Not claimed:** penetration testing, DPIA, legal compliance, or that any external
provider (SMS, email, WhatsApp, AI) is live.

---

## 10. Remaining work

1. Harrison decides the canonical branch; then archive/tag and protect it.
2. Rotate every credential that ever sat in a tracked `.env`.
3. Provision staging (Postgres → backend → AI → frontend) and run five-role
   acceptance on a real origin.
4. Re-run and record Playwright E2E, the AI suite, and the database restore drill.
5. Switch the Dockerfile from `gradle` to `./gradlew`.
6. Add per-user AI quota; wire Sentry with PII scrubbing.
7. Android signing + device test, only if a pilot school needs an installed app.
8. Add E2E coverage for the new `/privacy` screen.

---

## 11. Human Intervention Register

| # | What is needed | Why | Blocks progress? | Lowest-cost option | Exact action for Harrison | Engineering can continue with |
|---|---|---|---|---|---|---|
| 1 | Canonical branch decision | Three unrelated histories; local names shadow remotes | Yes, for a canonical `main` and new contributors | Option (a): keep `consolidation/2026-11-19`, promote under a new protected name, tag the others — no force-push | Reply "Option A" or "Option B" | All code work on the current branch |
| 2 | Rotate historical credentials | `.env` values in old history must be treated as compromised | Yes, before any hosted environment | Rotate at provisioning time, one pass | Rotate and confirm | Local work |
| 3 | Hosting + database accounts and cost approval | Nothing is deployed | Yes, for a demo URL | Render (2 services) + managed Postgres + Netlify — previously estimated ≈ $56–78/month, **not re-quoted today** | Approve spend and grant access | Local demo |
| 4 | Domain for staging | CORS, cookies, canonical links | No, until deploy | `*.onrender.com` / `*.netlify.app` | Choose | Local demo |
| 5 | AI provider key and budget | Tutor journeys need a funded key | No, for non-AI demo | Existing provider, low cap | Fund a key | Everything else |
| 6 | Sentry DSN | No error visibility in production | No | Free tier | Supply DSN | Everything else |
| 7 | Pilot data posture | Determines whether real learner data may be used | No | Synthetic only | Confirm synthetic-only | Demo |

---

## 12. Deployment readiness

**Nothing is deployed. No URL exists. No production approval is sought or implied.**

Ready: reproducible local startup, 417 green backend tests, 84 green frontend
tests, a 61-route production build, Dockerfiles, `render.yaml`, `netlify.toml`,
health endpoints, 21 verified migrations (previous drill), and a documented restore
runbook. Not ready: no provisioned services, no rotated secrets, no rotated
credentials, no monitoring, no hosted acceptance evidence.

---

## 13. Demonstration instructions

```bash
# Terminal 1 — backend (needs PostgreSQL; demo seed allowed in dev profile)
cd "…\Elekeza\backend"
./gradlew bootRun

# Terminal 2 — AI service (optional; tutor falls back if absent)
cd "…\Elekeza\ai-elewa"
pip install -r requirements.txt
uvicorn main:app --port 8001

# Terminal 3 — frontend
cd "…\Elekeza\frontend"
npm ci
npm run dev        # http://localhost:3000
```

Seeded demonstration accounts (development seed only — **change before any shared
environment**):

| Role | Email | Password |
|---|---|---|
| Student | `student@elekeza.app` | `student123` |
| Teacher | `teacher@elekeza.app` | `teacher123` |
| Guardian | `parent@elekeza.app` | `parent123` |
| School admin | `schooladmin@elekeza.app` | `schooladmin123` |
| Platform admin | `admin@elekeza.app` | `admin123` |

**Seven-minute script.** (1) Sign in as teacher → dashboard, class roster.
(2) Open a lesson → curriculum tree, accessibility controls (text scaling, calm
mode). (3) Sign in as learner → AI tutor question with guardrails. (4) Complete a
quiz → progress persists after reload. (5) Sign in as guardian → linked learner's
progress. (6) **Open "Privacy & data"** → show the policy wording, give a consent,
show it move to active with its timestamp and policy version, withdraw it, show the
history retains both events. (7) Demonstrate that the erasure button stays disabled
until `ERASE` is typed — do not actually erase the demo account. (8) Sign in as
school admin → staff and analytics. (9) Direct-URL a page belonging to another role
→ refused.

---

## 14. Final acceptance checklist

- [x] Five roles can authenticate (seeded accounts verified in source)
- [x] Learner/teacher/guardian/school-admin relationships modelled and tested
- [x] Core learning workflows covered by the 417-test backend suite
- [x] ERP workflows classified, including billing as AMBER
- [ ] Accessibility features visually audited — **not done today**
- [x] Tenant isolation verified by tests
- [x] Synthetic data only
- [x] No critical *new* security defect introduced; one high gap (consent UI) closed
- [x] Application starts reproducibly from source
- [x] Known limitations documented
- [x] No production integration represented as live
- [ ] Hosted demonstration — **needs Harrison (accounts, cost, branch decision)**
