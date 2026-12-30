#!/usr/bin/env bash
# Isolated backup -> restore drill for the final 2026-12-19 verification.
# Requires: scripts/staging-gate.sh --keep-db has finished, leaving the
# gate-owned database `elekeza_staging_gate` on PostgreSQL :5433.
# Creates its own throwaway database, restores a pg_dump into it, boots the
# prod-profile backend against the restored copy, verifies health + data,
# then drops only the throwaway database. Never touches existing databases.
set -euo pipefail
PSQL="${GATE_PSQL:-/c/Program Files/PostgreSQL/15/bin/psql.exe}"
PG_DUMP="${PG_DUMP:-/c/Program Files/PostgreSQL/15/bin/pg_dump.exe}"
PG_RESTORE="${PG_RESTORE:-/c/Program Files/PostgreSQL/15/bin/pg_restore.exe}"
PGHOST="${GATE_PGHOST:-localhost}"
PGPORT="${GATE_PGPORT:-5433}"
PGUSER="${GATE_PGUSER:-postgres}"
export PGPASSWORD="${GATE_PGPASSWORD:-postgres}"
SRC_DB="elekeza_staging_gate"
DST_DB="elekeza_restore_drill_final"
BE_PORT=8097
JAR="backend/build/libs/elekeza-backend-0.0.1-SNAPSHOT.jar"
WORK="$(mktemp -d)"
DUMP="$WORK/elekeza_staging_gate.dump"
BE_LOG="$WORK/restore-backend.log"
BE_PID=""
CREATED=false

q() { "$PSQL" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$1" -tAc "$2" | tr -d '\r\n'; }
cleanup() {
  set +e
  if [ -n "$BE_PID" ]; then
    PID=$(netstat -ano 2>/dev/null | grep -E "TCP +[^ ]*:$BE_PORT +[^ ]* +LISTENING" | awk '{print $NF}' | head -1)
    [ -n "${PID:-}" ] && taskkill.exe //PID "$PID" //F //T >/dev/null 2>&1
  fi
  if [ "$CREATED" = true ]; then
    "$PSQL" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d postgres -q -c "DROP DATABASE IF EXISTS $DST_DB WITH (FORCE);" >/dev/null 2>&1
    echo "throwaway restore database dropped"
  fi
  rm -rf "$WORK"
}
trap cleanup EXIT

[ -f "$JAR" ] || { echo "FAIL: backend JAR missing"; exit 1; }
SRC_ROWS=$(q postgres "SELECT count(*) FROM pg_database WHERE datname='$SRC_DB'")
[ "$SRC_ROWS" = "1" ] || { echo "FAIL: source gate database $SRC_DB not found (run staging-gate.sh --keep-db first)"; exit 1; }
if [ "$(q postgres "SELECT count(*) FROM pg_database WHERE datname='$DST_DB'")" != "0" ]; then
  echo "FAIL: destination database $DST_DB already exists; refusing to touch it"; exit 1
fi
if netstat -ano 2>/dev/null | grep -qE "TCP +[^ ]*:$BE_PORT +[^ ]* +LISTENING"; then
  echo "FAIL: port $BE_PORT is already in use"; exit 1
fi

echo "== 1. Source database facts"
echo "source_db=$SRC_DB"
echo "tables_before=$(q "$SRC_DB" "select count(*) from information_schema.tables where table_schema='public'")"
echo "constraints_before=$(q "$SRC_DB" "select count(*) from information_schema.table_constraints where constraint_schema='public'")"
echo "indexes_before=$(q "$SRC_DB" "select count(*) from pg_indexes where schemaname='public'")"
echo "users_before=$(q "$SRC_DB" "select count(*) from users")"
echo "flyway_before=$(q "$SRC_DB" "select version || '|' || (select count(*) from flyway_schema_history where success) from flyway_schema_history where success order by installed_rank desc limit 1")"

echo "== 2. pg_dump -Fc"
START=$(date +%s)
"$PG_DUMP" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$SRC_DB" -Fc --no-owner --no-acl -f "$DUMP"
DUMP_SECONDS=$(( $(date +%s) - START ))
DUMP_SIZE=$(stat -c%s "$DUMP" 2>/dev/null || wc -c < "$DUMP")
DUMP_SHA=$(sha256sum "$DUMP" | awk '{print $1}')
echo "dump_bytes=$DUMP_SIZE dump_seconds=$DUMP_SECONDS sha256=$DUMP_SHA"

echo "== 3. Restore into new isolated database $DST_DB"
"$PSQL" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d postgres -q -c "CREATE DATABASE $DST_DB;"
CREATED=true
START=$(date +%s)
"$PG_RESTORE" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$DST_DB" --no-owner --no-acl --exit-on-error "$DUMP"
RESTORE_SECONDS=$(( $(date +%s) - START ))
echo "restore_seconds=$RESTORE_SECONDS"

echo "== 4. Restored data verification"
TABLES=$(q "$DST_DB" "select count(*) from information_schema.tables where table_schema='public'")
CONSTRAINTS=$(q "$DST_DB" "select count(*) from information_schema.table_constraints where constraint_schema='public'")
INDEXES=$(q "$DST_DB" "select count(*) from pg_indexes where schemaname='public'")
FKS=$(q "$DST_DB" "select count(*) from information_schema.table_constraints where constraint_type='FOREIGN KEY'")
USERS=$(q "$DST_DB" "select count(*) from users")
SMOKE=$(q "$DST_DB" "select count(*) from users where email like 'gate-smoke-%@staging-gate.invalid'")
FLYWAY=$(q "$DST_DB" "select version || '|' || (select count(*) from flyway_schema_history where success) || '|' || (select count(*) from flyway_schema_history where success = false) from flyway_schema_history where success order by installed_rank desc limit 1")
echo "tables_after=$TABLES constraints_after=$CONSTRAINTS indexes_after=$INDEXES foreign_keys_after=$FKS users_after=$USERS gate_smoke_users=$SMOKE flyway_after=$FLYWAY"
[ "$TABLES" = "$(q "$SRC_DB" "select count(*) from information_schema.tables where table_schema='public'")" ] || { echo "FAIL: table count mismatch"; exit 1; }
[ "$CONSTRAINTS" = "$(q "$SRC_DB" "select count(*) from information_schema.table_constraints where constraint_schema='public'")" ] || { echo "FAIL: constraint count mismatch"; exit 1; }
[ "$USERS" = "$(q "$SRC_DB" "select count(*) from users")" ] || { echo "FAIL: user count mismatch"; exit 1; }
[ "$SMOKE" = "1" ] || { echo "FAIL: expected exactly one gate smoke user, got $SMOKE"; exit 1; }

echo "== 5. Boot prod-profile backend against restored database (port $BE_PORT)"
DB_URL="jdbc:postgresql://$PGHOST:$PGPORT/$DST_DB" \
DB_USER="$PGUSER" DB_PASSWORD="$PGPASSWORD" \
JWT_SECRET="restore-drill-secret-0123456789abcdef0123456789abcdef" \
AI_INTERNAL_SECRET="restore-drill-internal" \
FRONTEND_URL="http://localhost:3105" \
CORS_ALLOWED_ORIGINS="http://localhost:3105" \
DEMO_SEED_ENABLED=FALSE SECURE_COOKIES=false \
java.exe -jar "$JAR" --spring.profiles.active=prod --server.port=$BE_PORT >"$BE_LOG" 2>&1 &
BE_PID=$!
HEALTH=""
for i in $(seq 1 60); do
  HEALTH=$(curl -s -o /dev/null -w '%{http_code}' "http://127.0.0.1:$BE_PORT/actuator/health" 2>/dev/null || true)
  [ "$HEALTH" = "200" ] && break
  kill -0 "$BE_PID" 2>/dev/null || { echo "FAIL: backend died during restored-DB boot"; tail -30 "$BE_LOG"; exit 1; }
  sleep 2
done
echo "restored_db_backend_health=$HEALTH"
GREP_GUARD=$(grep -c "Production provider guard passed" "$BE_LOG" || true)
echo "prod_guard_passed_log_lines=$GREP_GUARD"
[ "$HEALTH" = "200" ] || { echo "FAIL: backend health on restored DB was $HEALTH"; tail -30 "$BE_LOG"; exit 1; }
[ "$GREP_GUARD" -ge 1 ] || { echo "FAIL: prod provider guard did not log pass"; exit 1; }

echo "== RESULT: ISOLATED RESTORE DRILL PASSED"
