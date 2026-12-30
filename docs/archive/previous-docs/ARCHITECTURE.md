# Elekeza — ARCHITECTURE

> **Authoritative architecture reference.** Maintained set: see the root [`README.md`](../README.md).
> Verified against the running stack on branch `consolidation/2026-11-19` (HEAD `6247791`).

## 1. High-level system architecture

**Modular monolith, one repository, package boundaries — no microservices.**

```text
Browser / PWA (desktop, tablet, phone)  ──HTTPS──►  Next.js frontend (App Router, PWA, Capacitor shell)
        │                                        │  same-origin /api/* proxy (next.config.ts rewrite)
        ▼                                        ▼
   Next.js frontend (App Router, PWA, Capacitor shell)
        │  HTTPS, JWT httpOnly cookies
        ▼
   Spring Boot 3.2 backend (Kotlin) — :8080 (Docker / prod profile)
        │  SQL (Flyway V1–V23)
        ▼
   PostgreSQL 16
        │  HTTP + X-Internal-Key
        ▼
   FastAPI ai-elewa (Python) — :8000 (Docker) / :8001 (local)
        ▼
   LLM provider (Groq | OpenAI | Anthropic | Google)
```

```text
Elekeza/  (single Git repo)
├── backend/       Kotlin 1.9.23 · Spring Boot 3.2.4 · JDK 17 (Docker) / 21 (local) · Flyway V1–V23 · 42 controllers · 75 test classes
├── ai-elewa/      Python · FastAPI · 4-stage pipeline · 4 endpoints · 4 LLM providers · 21 test modules
├── frontend/      Next.js 16.4.6 (webpack) · React 19.2.3 · PWA · Capacitor 8.4.1 (Android shell) · 61 routes
├── infrastructure/ nginx templates + TLS override
├── scripts/       db-backup.sh · db-restore-drill.sh · staging-gate.sh
├── docs/          The eight-file maintained documentation set
└── .github/workflows/ci.yml   4 jobs: backend · frontend · e2e · ai-elewa
```

**Deviation from the proposed `apps/` layout — documented, not accidental.** The mandate suggested
`apps/{backend,ai-service,frontend}`; the repository keeps `backend/`, `ai-elewa/`, `frontend/` at the
root because every deploy artefact references those paths (backend/Dockerfile, ai-elewa/Dockerfile,
frontend/Dockerfile, render.yaml rootDir, frontend/netlify.toml, ci.yml working-directory,
frontend/android/ Capacitor paths, scripts/*.sh). Moving them would rewrite every path in one shot and
invalidate the Android build without adding runtime value before launch.

Mapping: `apps/backend` → `backend/`, `apps/ai-service` → `ai-elewa/`, `apps/frontend` → `frontend/`.
`shared/` does not exist because the three services share no compiled code — only wire contracts
(HTTP + JSON), which is the correct boundary.

## 2. Frontend architecture

- **Framework:** Next.js 16 App Router, TypeScript, Tailwind CSS 3, `next-pwa`, webpack builds
  (`next build --webpack`; Turbopack rejected a BOM in globals.css).
- **Routing:** route groups `(app)` and `(public)`; thin pages hold routing only; domains live in
  `src/features/<domain>/` with `api.ts`, `screens/`, `components/`. Shared UI kit in `src/components/ui/`;
  one HTTP client in `src/lib/api/`; data loading via TanStack Query.
- **Learner primitives:** `LearningCompanion`, `Celebration`, `LevelProgress` (`features/learner`),
  `useOfflineSync` (`features/quiz`), `useAccessibilitySettings` (`features/accessibility`).
- **Elekeza Assist:** floating assistant — sidebar-width aware via the `collapsed` prop, opaque token
  surface, Esc/focus-return, `elekeza:assist-open` event, `role="dialog"` + focus trap when open, reduced
  motion aware, ≥44px trigger, never auto-opens, never pretends to be human, geometry-safe (never
  intercepts sidebar Logout or mobile bottom nav).
- **PWA:** Workbox service worker — app-shell precache; NetworkFirst for `/api/content/*`, quiz starts,
  progress, notifications, `/api/learner/preferences` (7-day, 100-entry caches).
- **Two accessibility preference surfaces (documented, deliberate):** local `elekeza-settings`
  (instant, all roles; one provider owns it and the theme) and server `/learner/preferences` +
  `/dashboard/settings` mirror → `accessibility_profiles` (per-user persistence).

## 3. Backend architecture

- **Framework:** Kotlin / Spring Boot 3.2.4. Java 17 (Docker) / 21 (local). Modular monolith with
  package-per-domain under `com.elekeza.backend`.
- **Auth:** JWT access (15 min) / refresh (7 days) in `elekeza_access` / `elekeza_refresh` HTTP-only
  cookies; `Secure` flag controlled by `SECURE_COOKIES` (true in prod); access SameSite=Lax, refresh
  Strict. Refresh tokens opaque, SHA-256 hashed in `refresh_tokens`, rotated on use; reuse of rotated /
  revoked → 401.
- **CSRF:** `CookieCsrfTokenRepository` (XSRF-TOKEN cookie + `X-XSRF-TOKEN` header); `/api/auth/csrf`
  mints. Enforced on all mutating POSTs; narrow deliberate exempt list (login, register, refresh, csrf,
  forgot/reset, `/api/payments/callback`).
- **RBAC / tenancy:** server-side on every protected endpoint (`JwtAuthFilter` + `@PreAuthorize`);
  five roles STUDENT, TEACHER, GUARDIAN, ADMIN, SCHOOL_ADMIN (SCHOOL_ADMIN ≠ ADMIN). Object-level
  checks: `ContentAccessGuard` (content/quiz/adaptation), guardian ward-link checks, class-session
  authorization, staff/student endpoints require `institutionId == caller.institutionId` (ADMIN exempt).
- **Rate limiting:** Bucket4j, 5 attempts / 60 s per email+IP → 429 (in-process; single-instance fine for
  pilot; Redis provisioned in compose but not yet consumed by backend code).

## 4. AI service architecture

- **Service:** Python / FastAPI (0.115), 4-stage pipeline: stage1 profile → stage2 simplify → stage3
  verify → stage4 concepts; retry-with-correction; output schema-validated (`LessonJSON` / `QuizJSON`).
- **Auth:** backend → AI via `X-Internal-Key` shared secret (`AI_INTERNAL_SECRET` ↔ `INTERNAL_SECRET`).
  **Fail-closed:** an unset/empty `INTERNAL_SECRET` authenticates nothing (P0 fixed 2026-10-03; verified
  live both directions — unset → 401 on every endpoint incl. `/docs`, valid key → passes). Backend
  `ai.internal-secret` is fail-fast at boot; dev fallback removed outside dev profile.
- **Providers:** Groq (default), OpenAI, Anthropic, Google. Deterministic mock provider available;
  mock can never silently ship to prod (mock requires explicit `AI_CLIENT_TYPE=mock`).
- **Safety:** `AdaptationSafety` rejects diagnostic phrasing, enforces key-term preservation + length
  floor; invalid AI output never shown; no layer fakes success; personalization path sends neutral
  learner context + content text only.

## 5. Database and persistence

- **PostgreSQL 16** in production; **H2 (MODE=PostgreSQL)** for dev/tests. **Flyway owns the schema**
  (`ddl-auto: validate` in prod — Hibernate boot fails on drift, doubling as a full consistency check).
- **Migrations:** V1–V23 (baseline → pilot completion → curriculum → devices/billing → demo-admin fix →
  messaging sender → payment integrity → feature flags → deadline county scope → privacy
  consent/erasure/retention → learner grade level → SMS/email delivery, AI usage records/quotas,
  platform admin approval and payment reconciliation).
- **Key relationships:** `users.institution_id` deliberate soft reference (no FK); `guardian_links
  (guardianId, learnerId, relationship, is_active, expires_at, revoked_at)` — authorization uses
  *currently active* links only; attendance uniqueness (class, session/day); finance balance derived as
  `charges − allocations`; M-Pesa transactions idempotent on callback; password reset tokens hashed,
  single-use, expiring; engagement events append-only, no PII.

## 6. Authentication and service communication

- Login → `elekeza_access` JWT (httpOnly, SameSite=Lax, Secure unless dev) + `elekeza_refresh`
  (httpOnly, Strict) → every request → `JwtAuthFilter` → CSRF double-submit → expire →
  `POST /api/auth/refresh` rotates opaque hashed refresh token; reuse → 401.

## 7. Integrations

| Integration | Status |
|---|---|
| PostgreSQL / Flyway | FUNCTIONAL (V1–V23 on PostgreSQL 15.17; fresh-DB gate verified 2026-12-19; PostgreSQL 16+ not re-verified) |
| AI (ai-elewa → LLM) | CODE-READY / BLOCKED on real key; P0 fail-open FIXED + live-verified fail-closed; r3 ship authorization pending |
| M-Pesa / Daraja | PARTIAL — mock gateway; live blocked on credentials; sandbox code path verified |
| Email (JavaMail) | MOCK default; real blocked on credentials |
| SMS (Africa's Talking) | MOCK default; real blocked on credentials |
| Storage (Cloudflare R2) | MOCK default (local disk for pilot); real R2 code/unit tests exist; live verification blocked on credentials |
| Redis | PROVISIONED, NOT CONSUMED by backend code |
| Google OAuth | NOT IMPLEMENTED (dead surface removed) |
| Observability (Sentry / Langfuse) | NOT CONFIGURED |

## 8. Request and data flows (learner learning loop)

```text
learner login → learner home (one primary action)
→ lesson (content from /content/lessons/{id}; presentation adapted by preferences)
→ practice quiz (server-scored; offline answers queue in IndexedDB)
→ LessonProgress updated transactionally with quiz completion
→ gamification recomputed from persisted completions
→ guardian notification (in-app; SMS/email if providers configured)
→ teacher support/progress surfaces re-read the same completion data
```

Every pilot-report claim traces back to completed quiz attempts and lesson-progress rows.

## 9. Deployment topology

`docker-compose.yml`: postgres, redis, backend (docker profile), ai-service, frontend, nginx
(80/443; `docker-compose.tls.yml` opt-in TLS override). `DEMO_SEED_ENABLED` defaults FALSE; `FEES_MPESA_MODE`
defaults mock.

- **Docker Compose (local):** 6 services, healthchecks, verified dry-run (6/6 healthy, HTTPS 200, HTTP→HTTPS
  301, migrations, users=0 with seed gate off).
- **Render + Netlify (hosted):** backend + AI on Render, frontend on Netlify; keep-alive cron mandatory on
  starter tier (free/starter sleeps and the tutor appears broken on first request).

## 10. Scalability and resilience

- Single shared database (shared schema, `institution_id` scoping) — deliberate for pilot scale.
- In-process rate limiting (single-instance assumption) — fine for pilot; Redis backing before multi-
  instance.
- AI retries with correction; deterministic fallbacks everywhere; honest degradation (AI down → stores raw
  text, returns `adapted: false` + honest error).
- Offline PWA: app-shell precache; NetworkFirst for content/quiz/progress/notifications/preferences.
- Known architectural debt: legacy UUID `learners`/`guardians` tables coexist with `users(id)`-scoped
  modern domains; per-learner deletion workflow not implemented (documented must-have before scale).

## 11. Architectural decisions and trade-offs

1. **Modular monolith, one repo, three deployables** — not microservices: fast to build, simple to
   operate, deployable boundaries via Docker + internal HTTP. Revisit only with proven scale pressure.
2. **`users.institution_id` soft reference** (no FK) — dev seed creates institution-less teachers;
   isolation enforced in service layer and tested. Deliberate.
3. **Shared database over service-per-bounded-context** — deliberate trade-off for pilot; documented.
4. **Server-side tenancy (not filters)** — client-supplied IDs never trusted; tested via cross-tenant
   IDOR matrices.
5. **Deterministic adaptation engine + AI layer** — deterministic path is curriculum-preserving and
   safe; AI path adds simplification; safety validation on both.
6. **Fail-closed AI auth** — P0 fixed (2026-10-03); remaining work is the AI r3 release authorization.

## 12. Architectural inconsistencies and target architecture

**Current inconsistencies:**
- Two accessibility preference surfaces (local + server) — deliberate, documented; unification is
  future work.
- Legacy dual learner identity — known debt.
- Redis provisioned but unused.
- Port drift between docs (9090/8080/8085/8097/8000/8001) — operational documentation debt.

**Proposed clean target architecture (separate from current):**
- Extract background jobs (notification fan-out, engagement ingestion, retention/erasure) into a
  queue (Redis Streams / Postgres-backed) so request paths stay fast and offline writes queue safely.
- Introduce per-learner deletion workflow before any scale beyond one pilot cohort.
- Adopt full CSP + structured security-event logging before revenue.
- Move to multi-instance-safe rate limiting and cache.
