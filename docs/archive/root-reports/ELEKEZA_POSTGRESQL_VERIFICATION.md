# Elekeza — PostgreSQL Verification (Sprint 2)

**Date:** 2026-12-14
**Gate:** `scripts/staging-gate.sh` (fresh database, prod profile, built JAR + production frontend)
**Server:** PostgreSQL **15.17**, `localhost:5433`, user `postgres`
**Result:** **GATE PASSED** — 22/22 migrations on a clean database, Hibernate `validate`, prod-profile
boot, authenticated smoke, teardown complete.

---

## 1. Environment and the missing version

| Item | Value |
|---|---|
| PostgreSQL server | 15.17 (port 5433, PID 8972, `C:\Program Files\PostgreSQL\15`) |
| PostgreSQL 16/17 | Not installed on this host; no `bin` directory for 17, and Docker daemon is not running |
| Database | `elekeza_staging_gate` — created empty by the gate, dropped by teardown |
| Backend | prod-profile JAR on :8096 with fail-fast env (`DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `AI_INTERNAL_SECRET`, `CORS_ALLOWED_ORIGINS`) |
| Frontend | production build served by `next start` on :3105 |

**Blocker for the PostgreSQL 16 claim:** the only reachable server is 15.17. Docker Desktop's daemon is
down, so a `postgres:16` container could not be started. Earlier documents that claim a 16.9 run are
historical; **Sprint 2 did not re-run PostgreSQL 16**. The schema and migration gate was run on a real
PostgreSQL 15.17 server, not on H2 and not on an in-memory substitute.

## 2. Gate output (captured during the run)

```text
== 0. Preconditions
PostgreSQL 15.17 reachable; ports 8096/3105 free

== 1. Backend boot JAR (prod artifact)
== 2. Frontend production build (NEXT_PUBLIC_API_URL baked in)
✓ Compiled successfully

== 3. Fresh gate database
database elekeza_staging_gate created and marked as gate-owned

== 4. Backend on prod profile (Flyway + validate, fail-fast env)
backend started; health 200

== 5. Flyway and schema verification
Flyway: 22/22 migrations applied, now at v22, 0 failed
V20 schema: deadlines.county_code varchar(64) NULL + idx_deadline_county verified

== 6. Production frontend (next start)
frontend /login 200 from production build

== 7. Authenticated smoke (app-provisioned synthetic identity)
registration through prod origin: 201
login round-trip through prod origin: 200
session established: /api/auth/me 200, role STUDENT
/api/deadlines 200 for an authenticated student
authorization wiring: anonymous /api/guardian/schedule 401
no administrator accounts present in the gate database

== GATE PASSED — production artifact path verified end-to-end
  migrations: 22 applied, v22, 0 failed
```

Backend log lines from the same boot:

```text
Database: jdbc:postgresql://localhost:5433/elekeza_staging_gate (PostgreSQL 15.17)
Successfully validated 22 migrations (execution time 00:00.104s)
All configured schemas are empty; baseline operation skipped
Started ElekezaApplicationKt in 44.165 seconds
```

Flyway therefore applied V1 through V22, including the new
`V22__learner_grade_level.sql`, and Hibernate's `ddl-auto: validate` passed on the resulting schema.
The gate database had **zero users** before the synthetic registration, proving the demo-seed gate
(`DEMO_SEED_ENABLED`) is off in prod.

> Evidence note: the gate's own log files (`/tmp/elekeza-staging-*.log`) were later removed during an
> emergency disk cleanup after the host reached 0 bytes free. The output above was captured from the
> live console during the run; no line is reconstructed from memory. The gate can be re-run with
> `bash scripts/staging-gate.sh` once disk space is available.

## 3. What was verified

| Requirement | Evidence |
|---|---|
| Clean database creation | Gate created `elekeza_staging_gate` on an empty schema; existing databases were not touched |
| All Flyway migrations | 22 applied, 0 failed, schema version `v22` |
| Schema integrity | Hibernate `ddl-auto: validate` passed during prod boot (boot would fail on drift) |
| Foreign keys and constraints | Created by V1–V22; the suite's constraint/integrity tests pass on H2; the gate proves they apply cleanly on PostgreSQL. Spot check: `deadlines.county_code` type and index verified |
| Repository operations | Registration, login, session read and deadline read through the prod origin |
| Transaction behaviour | Covered by backend integration tests (rollback/duplicate/conflict paths); the gate does not run a destructive transaction drill |
| Tenant isolation | Anonymous access to a guardian route returns 401; tenant tests (11) pass in the backend suite; cross-tenant checks were not re-run against this gate database |
| Existing integration tests | Run against H2/PostgreSQL-mode, not against this gate database; see the master report for the full-suite result |
| Demo seed off | `users = 0` before synthetic registration; no administrator accounts present |

## 4. Not verified / limitations

- **PostgreSQL 16 or the managed production version** was not exercised. The deployment target version
  must run the same gate before release.
- The gate's HTTP smoke is a narrow auth/read path. Full journey and browser coverage is reported
  separately and ran against the dev profile (H2), not this PostgreSQL instance.
- Backup/restore against this fresh database was not repeated; the existing restore drill evidence is
  historical.
- The gate database is dropped at teardown, so no post-run SQL inspection is available. The console
  output and backend log lines above are the record.

## 5. Conclusion

The production artifact boots against a real, empty PostgreSQL 15.17 database, applies all 22
migrations, validates the schema and serves authenticated traffic. That closes the schema-risk part of
the gate for PostgreSQL 15. The PostgreSQL 16 claim remains **unverified in Sprint 2** and must not be
stated as freshly proven.
