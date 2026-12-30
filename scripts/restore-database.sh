#!/usr/bin/env bash
# Elekeza isolated database restore + verification.
#
# Usage:
#   scripts/restore-database.sh <backup-file> <new-database-name>
#
# Safety rules:
#   * refuses to restore into an existing database (use a NEW database name);
#   * verifies the .sha256 sidecar when present;
#   * decrypts .dump.enc with BACKUP_ENCRYPTION_KEY_FILE when needed;
#   * does not drop or modify the source database;
#   * leaves the restored database in place for inspection (drop it manually
#     after verification if it is a throwaway drill database).
set -euo pipefail

if [ "$#" -ne 2 ]; then
  echo "Usage: $0 <backup-file> <new-database-name>" >&2
  exit 2
fi

BACKUP_FILE="$1"
TARGET_DB="$2"
PGHOST="${PGHOST:-localhost}"
PGPORT="${PGPORT:-5432}"
PGUSER="${PGUSER:-postgres}"
PSQL="${PSQL:-psql}"
CREATEDB="${CREATEDB:-createdb}"
PG_RESTORE="${PG_RESTORE:-pg_restore}"
OPENSSL="${OPENSSL:-openssl}"

if [ ! -f "$BACKUP_FILE" ]; then
  echo "[restore] ERROR: backup file not found: $BACKUP_FILE" >&2
  exit 1
fi

# Convert Git Bash POSIX paths to native paths for OpenSSL on Windows.
native_path() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi
}

# 1. Checksum verification (when sidecar exists).
if [ -f "$BACKUP_FILE.sha256" ]; then
  echo "[restore] verifying checksum"
  (cd "$(dirname "$BACKUP_FILE")" && sha256sum -c "$(basename "$BACKUP_FILE").sha256")
else
  echo "[restore] WARNING: no .sha256 sidecar found for $BACKUP_FILE" >&2
fi

# 2. Refuse to restore over an existing database.
if "$PSQL" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d postgres -Atc \
  "SELECT 1 FROM pg_database WHERE datname = '$TARGET_DB'" | grep -q '^1$'; then
  echo "[restore] ERROR: database '$TARGET_DB' already exists. Restore only into a NEW database." >&2
  exit 1
fi

# 3. Decrypt when encrypted.
input="$BACKUP_FILE"
tmp_plain=""
cleanup() { [ -n "$tmp_plain" ] && rm -f "$tmp_plain"; }
trap cleanup EXIT
case "$BACKUP_FILE" in
  *.enc)
    : "${BACKUP_ENCRYPTION_KEY_FILE:?BACKUP_ENCRYPTION_KEY_FILE is required for encrypted backups}"
    tmp_plain="$(mktemp)"
    "$OPENSSL" enc -d -aes-256-cbc -pbkdf2 -pass "file:$(native_path "$BACKUP_ENCRYPTION_KEY_FILE")" -in "$(native_path "$BACKUP_FILE")" -out "$(native_path "$tmp_plain")"
    input="$tmp_plain"
    ;;
esac

echo "[restore] creating isolated database '$TARGET_DB'"
"$CREATEDB" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" "$TARGET_DB"

echo "[restore] restoring into '$TARGET_DB'"
"$PG_RESTORE" --no-owner --no-acl --exit-on-error -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$TARGET_DB" "$input"

echo "[restore] verification"
tables="$("$PSQL" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$TARGET_DB" -Atc \
  "SELECT count(*) FROM information_schema.tables WHERE table_schema='public';")"
echo "[restore] public tables: $tables"
if "$PSQL" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$TARGET_DB" -Atc \
  "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL;" | grep -q '^t$'; then
  "$PSQL" -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$TARGET_DB" -Atc \
    "SELECT 'flyway latest=' || version || ' applied=' || count(*) || ' failed=' || sum(CASE WHEN success THEN 0 ELSE 1 END) FROM flyway_schema_history;"
fi
echo "[restore] OK — verify the backend boots against '$TARGET_DB' with ddl-auto=validate before any cutover."
