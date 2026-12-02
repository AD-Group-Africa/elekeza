# ELEKEZA — DEPLOYMENT READINESS

**Audit date:** 23 November 2026 · **Tree:** `consolidation/2026-11-19` @ `fa6e7aa` + 11 uncommitted paths
**Question answered:** *could this be deployed today, and would the deployed thing work?*

**Evidence grades:** VERIFIED (executed) · PARTIALLY VERIFIED (config read, not executed) · NOT VERIFIED · FAILED.

---

## 1. Verdict in one paragraph

The artefacts exist and are better than most pilots have: a Render Blueprint with health checks and `sync: false` secrets, a Netlify config, a six-service Compose file that validates, non-root containers, a non-destructive migration strategy, and an env contract that fails fast. **Nothing has ever been deployed**, and the container path contains a defect that would produce a frontend that cannot reach its backend (`DEP-01`). Two of the three CI gates never run on the branch that actually holds the work. There is no monitoring, no rollback rehearsal and no proven production database path. This is **config-ready, deployment-unproven, and one container fix away from being debuggable** — not launch-ready.

---

## 2. Deployment surface inventory

| Artefact | Path | State |
|---|---|---|
| Render Blueprint (backend + AI) | `render.yaml` | **Present**, 2 services, health checks, `autoDeploy: false` |
| Netlify (frontend) | `frontend/netlify.toml` | **Present**, security headers, PWA cache rules |
| Docker Compose (6 services) | `docker-compose.yml` | **Valid** (`docker compose config` exit 0) |
| TLS override | `docker-compose.tls.yml` | **Valid**, fail-fast on missing `NGINX_DOMAIN` |
| Backend image | `backend/Dockerfile` | Multi-stage, non-root `elekeza` user, JDK17 build / JRE17 run |
| Frontend image | `frontend/Dockerfile` | Multi-stage, `node:20-alpine` |
| AI image | `ai-elewa/Dockerfile` | Present (not built this session) |
| Reverse proxy | `infrastructure/nginx/nginx.conf` + `templates/nginx.conf.template` | TLS, HSTS, ACME webroot |
| GitHub Actions | `.github/workflows/ci.yml` | 4 jobs, **triggered only on `main`/`release/**` + PRs** |
| GitLab CI | `.gitlab-ci.yml` | 5 stages incl. SSH deploy to `elekeza.app` |
| DB backup / restore | `scripts/db-backup.sh`, `scripts/db-restore-drill.sh` | Present, **not executed this session** |
| Env contract | `.env.example` (104 lines), `ai-elewa/.env.example` | **Complete**, placeholders only |

---

## 3. Verified checks

| Check | Command | Result |
|---|---|---|
| Backend builds for production | `./gradlew bootJar` | **exit 0**, 97 MB fat jar |
| Frontend builds for production | `NEXT_PUBLIC_API_URL=… npm run build` | **exit 0**, 61 routes, PWA emitted |
| Compose file is valid | `docker compose config` | **exit 0**, 6 services + 3 volumes |
| TLS override validates | `docker compose -f docker-compose.tls.yml config` | **exit 1** — `NGINX_DOMAIN` unset. Documented fail-fast, not a defect |
| Backend health endpoint exists | `GET :8090/actuator/health` (dev profile) | **200** |
| AI health endpoint exists | `GET :8000/health` | **200** |
| AI internal auth | `POST /ai/simplify/text` no key | **401** |
| Prod profile contract | `application-prod.yaml` | Requires `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`, `FRONTEND_URL`; `ddl-auto: validate`; demo seed `FALSE` |
| Demo seed guard | `DemoSeedGuard` + `DemoSeedGuardTest` | Refuses startup with seeding ON outside dev/test |

---

## 4. Findings

| ID | Severity | Finding |
|---|---|---|
| **DEP-01** | **High** | Frontend container cannot reach the backend: Dockerfile declares no `ARG NEXT_PUBLIC_API_URL`, so Compose's build arg is ignored and `next build` bakes an absolute proxy target from the local `.env.local` (VERIFIED) |
| **DEP-02** | **High** | CI never runs on the branch that holds the work: `ci.yml` triggers only on `main`/`release/**` pushes and PRs. `consolidation/2026-11-19` has no push pipeline. |
| **DEP-03** | High | Production database path unproven: 21 migrations have never run on PostgreSQL in this audit; all executed tests used H2. |
| **DEP-04** | Medium | Nothing has ever been deployed; no remote health check, no smoke test on a public origin, no rollback rehearsal. |
| **DEP-05** | Medium | README's `docker compose up -d` does not produce a working stack: base `nginx.conf` expects certificates that the base file does not mount; TLS requires the override + host-issued certs. |
| **DEP-06** | Medium | No error reporting or uptime monitoring on backend or AI (`SENTRY_DSN_*` advertised, no SDK). |
| **DEP-07** | Medium | `PORT` is inert in the backend image (no `--server.port=${PORT}`); the app binds 8080 by default. Works only while the declared `PORT` is also 8080. |
| **DEP-08** | Medium | Netlify `publish = ".next"` alongside `@netlify/plugin-nextjs` is a known-misconfiguration pattern; unverified against Netlify. |
| **DEP-09** | Low | Compose makes `backend` depend on a healthy `redis`, but no backend code consumes Redis — an unused hard dependency in the startup graph. |
| **DEP-10** | Low | Two CI systems (GitHub Actions + GitLab CI) with different jobs, different target hosts (`staging.elekeza.app`/`elekeza.app` via SSH vs Render/Netlify). Ambiguous deployment ownership. |
| **DEP-11** | Low | HSTS policy contradicts itself: `SecurityConfig` deliberately sets `includeSubDomains(false)`; `nginx.conf` sends `includeSubDomains`. |
| **DEP-12** | Low | No release tag on the deployable commit (see lineage audit G-07). |

---

## 5. DEP-01 — the frontend container would proxy `/api` to itself (VERIFIED)

Three facts, each measured:

**1. Compose passes the build arg** (`docker-compose.yml`):

```yaml
frontend:
  build:
    args:
      NEXT_PUBLIC_API_URL: ${NEXT_PUBLIC_API_URL}
```

**2. The Dockerfile declares no `ARG`** — so Docker discards it:

```console
$ grep -c "ARG" frontend/Dockerfile
0
```

**3. `next build` bakes an absolute rewrite destination.** The Next config rewrites `/api/:path*` to `${NEXT_PUBLIC_API_URL}/api/:path*`, and the generated manifest contains a literal URL:

```console
$ python -c "json.load(open('.next/routes-manifest.json'))['rewrites']['afterFiles']"
[{'source': '/api/:path*',
  'destination': 'http://localhost:8097/api/:path*',
  'regex': '^/api(?:/((?:[^/]+?)(?:/(?:[^/]+?))*))?(?:/)?$'}]
```

`8097` is this workstation's development backend — it came from `frontend/.env.local`, which **`frontend/.dockerignore` does not exclude** (it ignores only `node_modules`, `.next`, `test-results`, `playwright-report`, `coverage`, `*.log`). Docker copies `.env.local` into the build context with `COPY . .`.

**Consequence:** the frontend image built by `docker compose build` would proxy every `/api/*` call to `http://localhost:8097` *inside the frontend container*, where nothing listens. Every authenticated screen returns 502. On a machine with no `.env.local`, the fallback is `http://localhost:8085` — also wrong inside a container. The only correct configuration (`NEXT_PUBLIC_API_URL=http://backend:8080` at build time) is never applied.

**Fix:** add `ARG NEXT_PUBLIC_API_URL` + `ENV NEXT_PUBLIC_API_URL=$NEXT_PUBLIC_API_URL` before `RUN npm run build`, and add `.env*` to `frontend/.dockerignore`. Two lines.

**Corollary — a documentation claim that survives only by accident:** `next.config.ts` throws if a production build has no `NEXT_PUBLIC_API_URL`, and the README says builds "refuse to start" without it. That check did **not** fire during this audit's build without the shell variable — because `frontend/.env.local` supplied it. The guard works, but it is satisfied by an untracked developer file, so a production build's API target is an accident of who built it.

---

## 6. DEP-02 — CI does not cover the release branch

```yaml
# .github/workflows/ci.yml
on:
  push:
    branches: [main, 'release/**']
  pull_request:
```

`consolidation/2026-11-19` — the only branch containing the complete product — is **not** in that list. Its recent commits (`fa6e7aa`, `c21a404`, `baed7f4`) were verified locally by a person or agent, never by the pipeline. Meanwhile `.gitlab-ci.yml` targets different hosts entirely.

**Consequence:** "CI is green" is not a statement anyone can make about this branch. The green results in `ELEKEZA_TEST_EVIDENCE.md` are local executions, and they depend on a developer machine (Windows, JDK 21, Node 24, a local `.env.local`).

**Fix:** add the consolidation branch (or `**`) to the trigger list, and resolve the GitHub-vs-GitLab duplication into one pipeline.

---

## 7. DEP-03 — the production database path is unproven

Every executed test in this audit ran against **H2 in PostgreSQL compatibility mode**. Flyway migrations did apply during those runs (the dev profile seeds via `DataInitializer`, tests use the test schema), but H2 is not PostgreSQL 16.

`docs/testing/TEST_RESULTS.md` records an inherited verification: *"21 migrations applied to a throwaway postgres:16-alpine, `ddl-auto: validate` passed, `/actuator/health` UP."* That is credible and specific — but it is **not this audit's evidence**, and the audit terms prohibit running migrations.

**Residual risk:** `V1→V21` on a clean PostgreSQL 16, then Hibernate `validate`. Specific things only real PG proves: `jsonb` columns (learning preferences, accessibility profiles), partial/unique indexes, `timestamptz` handling, and `ON CONFLICT`-style idempotency in the payment migrations. A failure here is a first-boot failure, not a subtle bug — which is good, but it means **deployment day is the test** unless the gate is run first.

**Fix:** run `scripts/staging-gate.sh` (or the documented throwaway-container procedure) against `postgres:16-alpine` before any pilot host exists, and attach the log.

---

## 8. DEP-04 / DEP-05 — nothing deployed, and the documented path is incomplete

There is no deployed URL, no remote health check, no TLS certificate, no rollback rehearsal, and no DNS record in evidence. `render.yaml` has `autoDeploy: false`, so even connecting the Blueprint deploys nothing until a human clicks.

The README (§17) says `docker compose up -d` brings up "postgres, redis, backend, ai-service, frontend, nginx". In the base file, `nginx` mounts only `./infrastructure/nginx/nginx.conf` and an **empty** `certbot_data` volume, while that config requires:

```nginx
ssl_certificate     /etc/letsencrypt/live/elekeza.app/fullchain.pem;
ssl_certificate_key /etc/letsencrypt/live/elekeza.app/privkey.pem;
```

No `/etc/letsencrypt` mount and no certbot service exist in the base file. nginx will fail its cert check and restart. The `docker-compose.tls.yml` override fixes this correctly (BYO certs, `envsubst`, `:?` guard) and documents the host certbot procedure — but it is **opt-in**, and the README does not require it.

Also note the base nginx config hard-codes `server_name elekeza.app www.elekeza.app`, so it cannot serve any other domain without the template override.

---

## 9. Environment contract (what a deployer must supply)

From `.env.example` and the two profiles — **all required in production**, none committed:

| Variable | Used by | Failure mode if missing |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | backend `application.yaml` | Boot fails (no default) |
| `JWT_SECRET` | `JwtUtil` | **Boot fails** (`${JWT_SECRET}` no default) |
| `CORS_ALLOWED_ORIGINS` | `SecurityConfig` | **Boot fails** (`@Value` no default); wildcard rejected at runtime |
| `FRONTEND_URL` | `app.frontend-url`, reset links | **Boot fails** |
| `AI_INTERNAL_SECRET` / `INTERNAL_SECRET` | backend ↔ ai-elewa | Boot fails / AI rejects all calls |
| `AI_PROVIDER`, `AI_API_KEY` | `ai-elewa/config.py` | AI service raises at import |
| `SECURE_COOKIES=true` | `AuthController` | Cookies sent over HTTP (must be true on TLS) |
| `DEMO_SEED_ENABLED` | Flyway V2 placeholder | **Leave unset/FALSE** — `TRUE` + non-dev profile is refused by `DemoSeedGuard` |
| `NEXT_PUBLIC_API_URL` | Next build (baked) | Falls back to `localhost:8085` (see DEP-01) |
| `SMS_PROVIDER`, `EMAIL_PROVIDER`, `STORAGE_PROVIDER` | providers | Default `mock` — safe, but nothing is delivered |
| `MPESA_*`, `FEES_MPESA_MODE` | payments | `stkPush` → 503; **see security SEC-02** |
| `HSTS_ENABLED` | `SecurityConfig` | Default false; Render/Netlify set true |

Fail-fast is real and was observed in configuration review: there is no silent production start with a placeholder JWT secret or an empty CORS list.

---

## 10. Deployment readiness score

| Dimension | Weight | Score | Basis |
|---|---|---|---|
| Buildable artefacts | 20% | 90 | All three build; frontend container wiring defect |
| Configuration completeness | 15% | 85 | Excellent env contract, health checks, fail-fast |
| Container orchestration | 15% | 45 | DEP-01, DEP-05, unused Redis dependency |
| CI/CD integrity | 15% | 35 | Branch not covered, two competing pipelines |
| Database migration confidence | 15% | 40 | 21 migrations present; PG16 unproven this audit |
| Observability | 10% | 15 | No error reporting, no uptime checks |
| Operability (backup, rollback, runbooks) | 10% | 55 | Scripts + runbooks exist; drill not executed |

**Weighted deployment readiness ≈ 56% — NOT READY.**

---

## 11. What "ready" requires (minimum)

1. Fix `DEP-01` (two lines) and exclude `.env*` from the frontend build context.
2. Run the PostgreSQL 16 gate and attach the log (`DEP-03`).
3. Add the release branch to CI triggers (`DEP-02`) and collapse the duplicate pipeline (`DEP-10`).
4. Deploy once, to a **preview** host, and run the 22-item smoke checklist plus the five-role acceptance against the public URL (`DEP-04`).
5. Add error reporting or accept, in writing, that failures are discovered by users (`DEP-06`).
6. Rehearse a rollback (previous image tag) once (`DEP-04`).

Items 1–3 are hours. Item 4 is a day including credentials. Items 5–6 are decisions, not engineering.
