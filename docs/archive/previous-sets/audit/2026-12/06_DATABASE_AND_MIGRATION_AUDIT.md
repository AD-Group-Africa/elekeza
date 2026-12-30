# 06 — DATABASE AND MIGRATION AUDIT

## 1. Migrations present (V1–V21)

| Version | Description |
|---|---|
| V1 | baseline schema |
| V2 | seed demo (gated by `demoSeedEnabled` placeholder, default FALSE) |
| V3 | quiz answers |
| V4 | support interventions deadlines |
| V5 | content raw text |
| V6 | notification links |
| V7 | personalization |
| V8 | exams |
| V9 | exam marking |
| V10 | attendance |
| V11 | school fees |
| V12 | assignments |
| V13 | pilot completion (accessibility profiles, guardian lifecycle) |
| V14 | curriculum hierarchy |
| V15 | devices regions billing |
| V16 | fix demo admin institution |
| V17 | messaging sender |
| V18 | payment integrity |
| V19 | feature flag overrides |
| V20 | deadline county scope |
| V21 | privacy consent erasure retention |

Checks performed on the migration set:

| Check | Result |
|---|---|
| Duplicate version numbers | ✅ none — 21 files, versions V1–V21 unique |
| Gaps in the sequence | ✅ none |
| Filenames match Flyway convention (`V<n>__<desc>.sql`) | ✅ |
| Forward-only history required? | Forward-only. **No rollback scripts exist** — recovery is restore-from-backup, which is why `scripts/db-backup.sh` / `db-restore-drill.sh` matter |

## 2. PostgreSQL verification — executed, with a stated limitation

The mission requires verification against **PostgreSQL 16**.

| Item | Result |
|---|---|
| PostgreSQL 16 installed on the audit host | ❌ **No.** `Get-Service` shows only `postgresql-x64-15`; `C:/Program Files/PostgreSQL/` contains `15` and `17` (17 has **no binaries**) |
| Docker `postgres:16-alpine` fallback | ❌ **Blocked** — `failed to connect to the docker API at npipe://…/dockerDesktopLinuxEngine` (daemon not running) |
| Real PostgreSQL available | ✅ **PostgreSQL 15.17**, service `postgresql-x64-15`, `:5433` |

**Because PG16 could not be provisioned, the PG16 gate is recorded as OPEN (blocker B-01).** It is
*not* claimed as passed. What was executed instead is a real-PostgreSQL gate on 15.17, and the
evidence is labelled accordingly.

### Executed gate (real PostgreSQL 15.17, fresh database)

Procedure: `DROP/CREATE DATABASE elekeza_audit_gate` → boot the packaged backend JAR on the **prod**
profile → let Flyway migrate → let Hibernate validate.

| Step | Observed |
|---|---|
| Initial state | `Current version of schema "public": << Empty Schema >>` |
| Migration run | `Successfully applied 21 migrations to schema "public", now at version v21 (execution time 00:02.094s)` |
| Per-migration success | `flyway_schema_history`: 21 rows, **all `success = t`** |
| Schema validation | `ddl-auto: validate` passed; application started (`Started ElekezaApplicationKt in 112.406 s`) |
| Tables created | **62** in `public` |
| Seed gate | `users` = **0** — `DEMO_SEED_ENABLED=FALSE` honoured; demo login → `401` |

Log: `artifacts/audit-2026-12/backend-prod-boot.log`.

**Conclusion:** the migration chain is internally consistent and applies cleanly to a real
PostgreSQL from empty, with schema validation enabled. The only unverified variable is the PG **16**
version specifically; there is no evidence of any PG16-incompatible SQL, but it is unproven.

## 3. Schema-integrity observations

| Observation | Assessment |
|---|---|
| `users.institution_id` is a **soft reference** (no FK) | Documented, deliberate: the dev seed creates institution-less teachers. Isolation is enforced in the service layer and covered by cross-tenant tests. Risk: a direct SQL write can create a cross-tenant orphan. |
| `guardian_links` carries `is_active`, `expires_at`, `revoked_at` | Lifecycle columns are the basis of authorization. A **duplicate active row per (guardian, learner)** is now prevented by the re-link fix in `TeacherController` (D-03). |
| Finance balance is **derived** (`charges − allocations`) | No stored balance to drift. Good. |
| Attendance uniqueness (class, session/day) | Present via V10 constraints. |
| M-Pesa idempotency on callback | `V18` payment integrity; enforced with `checkoutRequestId` keying. |
| Password-reset tokens | Hashed, single-use, expiring. |
| Engagement events | Append-only, no PII. |
| Legacy dual learner identity | Known debt: legacy UUID `learners`/`guardians` tables coexist with `users(id)`-scoped domains. Not remediated. |
| No rollback strategy | Forward-only migrations. Recovery = backup restore. Acceptable only while backups are proven (a restore drill is recorded as PASSED in earlier evidence; **not re-executed in this audit**). |

## 4. Backend test profile note

The automated backend suite runs on **H2 in PostgreSQL mode**, not PostgreSQL. That is a deliberate
CI trade-off, but it means the automated suite cannot catch PostgreSQL-specific SQL/DDL problems.
The **only** PostgreSQL evidence is the manual prod-profile gate above. If a PostgreSQL-specific
regression is introduced, CI will not detect it. This is a structural testing gap worth closing
(see `08_BLOCKERS_AND_DEPENDENCIES.md`, B-02).

## 5. Remediation required to close the database gate

1. Provision PostgreSQL **16** (Docker Desktop started, or a managed instance).
2. Run the same prod-profile boot against an **empty** PG16 database.
3. Expect: `Successfully applied 21 migrations … now at version v21`, then `validate` passing, then
   `users = 0`.
4. Record the log alongside this document.

Command shape used (works unchanged, only the host/port changes):

```bash
DB_URL="jdbc:postgresql://<pg16-host>:5432/<db>" DB_USER=... DB_PASSWORD=... \
JWT_SECRET=... AI_INTERNAL_SECRET=... CORS_ALLOWED_ORIGINS=... FRONTEND_URL=... \
SPRING_PROFILES_ACTIVE=prod SERVER_PORT=8097 \
java -jar backend/build/libs/elekeza-backend-0.0.1-SNAPSHOT.jar
```
