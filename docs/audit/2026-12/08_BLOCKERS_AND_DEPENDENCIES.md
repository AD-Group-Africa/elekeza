# 08 — BLOCKERS AND DEPENDENCIES

Each blocker states its impact, who owns resolution, and the exact requirement to close it.

## A. Release blockers

### B-01 — PostgreSQL 16 verification gate is still open

- **Type:** environment / verification
- **Impact:** The specified production database version has not been exercised. Migration, DDL and
  SQL compatibility with PG16 are **unproven** (proven only on PG 15.17). This is the one
  verification gate the mission explicitly requires that could not be satisfied here.
- **State:** audit host has PostgreSQL **15.17** only; `PostgreSQL/17` exists as a directory with no
  binaries; Docker daemon is **not running**, so `postgres:16-alpine` cannot start.
- **Owner:** engineering / infrastructure.
- **Exact resolution:** start Docker Desktop (or provision a PG16 instance), then boot the packaged
  JAR on the prod profile against an empty PG16 database and confirm
  `Successfully applied 21 migrations … now at version v21`, Hibernate `validate` passing, and
  `users = 0`. Procedure in `06_DATABASE_AND_MIGRATION_AUDIT.md` §5. **~20 minutes.**

### B-02 — No PostgreSQL in CI (structural testing gap)

- **Impact:** the backend suite runs on H2 in PostgreSQL mode. PostgreSQL-specific regressions
  (types, constraints, `ON CONFLICT`, sequence behaviour) will **not** be caught by CI. This is how
  a migration could break in production while CI stays green.
- **Owner:** engineering.
- **Exact resolution:** add a CI job running Flyway + `validate` against a `services: postgres:16`
  container. **~2–4 hours.**

### B-03 — No real AI provider key

- **Impact:** every AI capability is unverifiable end-to-end with a live model: content
  simplification, quiz generation, tutor chat. 55 `live_full` tests remain deselected. The
  **positive** path (a real lesson produced by a provider) has never been demonstrated in this
  environment.
- **State:** AI service is fail-closed and degrades honestly (verified). Deterministic/mock path
  works.
- **Owner:** operator supplies `AI_API_KEY` (Groq is the intended default).
- **Exact resolution:** set `AI_API_KEY` in `ai-elewa/.env` (or Render), restart, run
  `pytest tests -m live` then `-m live_full`, and exercise one tutor + one simplify call end-to-end.

### B-04 — AI r3 release authorisation outstanding

- **Impact:** the fail-closed fix is in the code and verified live, but shipping it is gated on an
  owner authorisation recorded in earlier audits. Until then the frozen release lineage and the
  current code disagree about what is approved to ship.
- **Owner:** owner (Harry).
- **Exact resolution:** written authorisation that the fail-closed AI auth change is approved for
  release.

## B. Credential-gated integrations

| ID | Integration | Variables needed | Owner | Consequence while blocked |
|---|---|---|---|---|
| B-05 | M-Pesa / Daraja | `MPESA_CONSUMER_KEY`, `MPESA_CONSUMER_SECRET`, `MPESA_PASSKEY`, `MPESA_SHORTCODE`, `MPESA_CALLBACK_URL` (+ `MPESA_MODE=live`) | operator + Safaricom approval | Fees are mock-only; no real payment can be taken or reconciled |
| B-06 | SMS (Africa's Talking) | `AFRICA_TALKING_API_KEY`, `AFRICA_TALKING_SENDER_ID` | operator | Guardian/teacher SMS never leaves the building |
| B-07 | Email (SMTP) | `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD` | operator | **Password reset generates a token but sends nothing** — account recovery is non-functional for real users |
| B-08 | Storage (R2) | `CLOUDFLARE_R2_*` | operator | Uploads stay on local disk (fine for a single pilot host; data loss on redeploy) |
| B-09 | Observability | `SENTRY_DSN_*`, `LANGFUSE_*` | operator | No error tracking or AI tracing |

> **B-07 deserves emphasis:** password reset is a basic account-recovery path and it is inert
> without SMTP. For a pilot with real guardians and teachers this is a P1 operational blocker.

## C. Missing capability

### B-10 — USSD is not implemented

- **Impact:** the mission lists USSD as an intended access channel for low-bandwidth/feature-phone
  users, which matters for the stated beneficiary group. There are **zero references** to USSD in
  backend or frontend source.
- **Owner:** product + engineering.
- **Exact resolution:** decide whether USSD is in pilot scope. If yes: a session lifecycle service,
  a gateway provider (e.g. Africa's Talking USSD), and tests. **Multi-day feature.**

### B-11 — Claimed learner dataset (28 CSV / 5,787 learners / 869 teachers) is absent

- **Impact:** no data-quality assessment, no preprocessing, no model evaluation, no integration is
  possible, because the corpus is not in the repository (`git ls-files '*.csv'` → 0). Any claim that
  the platform is validated against that corpus is currently **unsupported**.
- **Owner:** owner / data team.
- **Exact resolution:** supply the corpus location and its provenance, or withdraw the claim.

### B-12 — Mobile is a Capacitor WebView shell, not a native Kotlin app

- **Impact:** the brief expects a Kotlin Android implementation. What exists is a Capacitor 8 wrapper
  around the Next.js build. It was **not built, installed or tested** here.
- **Owner:** product decision.
- **Exact resolution:** confirm the wrapper is the intended shipping strategy; if so, build the APK
  and smoke-test it on a device. If a native app is required, that is a new workstream.

### B-13 — EL-F-007: class creation beyond seed data

- **Impact:** schools cannot create classes through the product; classes are seed-only. Blocks
  real school onboarding.
- **Owner:** owner (scope decision, recorded as pending for Harry).

### B-14 — No per-learner deletion workflow

- **Impact:** an erasure request for one learner (rather than a whole account) has no supported path.
  This is a child-data protection obligation before scaling beyond one pilot cohort.
- **Owner:** engineering + privacy.

### B-15 — Cross-instance rate limiting and caching

- **Impact:** Redis is provisioned but unused; rate limits live in process memory. Any deployment
  with more than one backend instance has ineffective rate limiting and no shared cache.
- **Owner:** engineering. Not blocking a single-instance pilot.

## D. Product / documentation accuracy

### B-16 — Roadmap overstates EL-NEW-02 as open

- `docs/ROADMAP-AND-RELEASE.md` §5 lists EL-NEW-02 (messages stored sender-only) as an open P1. The
  code already addresses it (recipient-addressed, `sender_id`, both inboxes, tenancy-checked). The
  **documentation is wrong**, which leads to under-crediting delivered work. Owner: whoever maintains
  the doc set; one-line correction.

### B-17 — Contradiction about the automated accessibility gate

- `.github/workflows/ci.yml` documents an "axe-core accessibility gate" in the e2e job, while
  `docs/ROADMAP-AND-RELEASE.md` lists an automated axe/WCAG CI suite as **pending**. Both cannot be
  true. Resolve by running the e2e suite and checking whether the gate executes.

### B-18 — `PORT` is ignored by the backend

- See D-04. Latent; benign only because `render.yaml` pins `PORT: 8080` to the default.

## E. Sequencing dependencies (what blocks what)

```text
B-01 (PG16)  ─┬─> database gate closed  ─> production DB readiness
              └─> B-02 (PG16 in CI) strengthens it permanently

B-03 (AI key) ─┬─> live AI proof ─> AI features demonstrable
               └─> B-04 (r3 authorisation) must also land to ship the fix

B-07 (SMTP) ────> password reset works ─> real users can recover accounts  [P1 for pilot]

B-05 (Daraja) ──> fees live ─> school finance demonstrable
B-06 (SMS)    ──> guardian notifications leave the building
B-13 (classes)──> school onboarding for a real cohort
B-10 (USSD)   ──> feature-phone access (scope decision first)
```
