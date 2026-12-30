#!/usr/bin/env bash
# Elekeza automated database backup (PostgreSQL custom format).
#
# Required env:
#   PGHOST, PGPORT, PGUSER, PGPASSWORD, PGDATABASE  (or use ~/.pgpass)
# Optional env:
#   BACKUP_DIR                 local dump directory (default: backups/db)
#   BACKUP_RETENTION_DAYS      delete local dumps older than N days (default: 30)
#   BACKUP_ENCRYPTION_KEY_FILE file containing a passphrase for OpenSSL AES-256
#                              encryption. When set, the plaintext dump is
#                              encrypted to <file>.enc and the plaintext removed.
#   BACKUP_OFFSITE_DIR         copy the final archive + checksum to this directory
#   BACKUP_OFFSITE_REMOTE      rclone remote:path to copy the archive to (for
#                              encrypted offsite storage)
#   PSQL, PG_DUMP, OPENSSL, RCLONE  optional tool overrides
#
# The script never overwrites an existing backup and never deletes the newest
# archive. It exits non-zero on any failure so schedulers can alert.
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-backups/db}"
BACKUP_RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-30}"
PGHOST="${PGHOST:-localhost}"
PGPORT="${PGPORT:-5432}"
PGUSER="${PGUSER:-postgres}"
PGDATABASE="${PGDATABASE:?PGDATABASE must be set}"
PG_DUMP="${PG_DUMP:-pg_dump}"
OPENSSL="${OPENSSL:-openssl}"
RCLONE="${RCLONE:-rclone}"

# Convert Git Bash POSIX paths to native paths for OpenSSL on Windows.
native_path() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -w "$1"; else printf '%s' "$1"; fi
}

umask 077
mkdir -p "$BACKUP_DIR"
ts="$(date -u +%Y%m%dT%H%M%SZ)"
base="elekeza-$ts.dump"
out="$BACKUP_DIR/$base"

echo "[backup] dumping database '$PGDATABASE' on $PGHOST:$PGPORT"
"$PG_DUMP" -Fc --no-owner --no-acl -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" -f "$out"

if [ -n "${BACKUP_ENCRYPTION_KEY_FILE:-}" ]; then
  if [ ! -f "$BACKUP_ENCRYPTION_KEY_FILE" ]; then
    echo "[backup] ERROR: BACKUP_ENCRYPTION_KEY_FILE not found" >&2
    rm -f "$out"
    exit 1
  fi
  enc="$out.enc"
  "$OPENSSL" enc -aes-256-cbc -pbkdf2 -salt -pass "file:$(native_path "$BACKUP_ENCRYPTION_KEY_FILE")" -in "$(native_path "$out")" -out "$(native_path "$enc")"
  rm -f "$out"
  out="$enc"
fi

archive="$(basename "$out")"
(cd "$BACKUP_DIR" && sha256sum "$archive" > "$archive.sha256")
size="$(wc -c < "$out" | tr -d ' ')"
echo "[backup] created $out ($size bytes) with checksum $archive.sha256"

if [ -n "${BACKUP_OFFSITE_DIR:-}" ]; then
  mkdir -p "$BACKUP_OFFSITE_DIR"
  cp "$out" "$BACKUP_OFFSITE_DIR/$archive"
  cp "$BACKUP_DIR/$archive.sha256" "$BACKUP_OFFSITE_DIR/$archive.sha256"
  echo "[backup] copied archive to offsite directory $BACKUP_OFFSITE_DIR"
fi

if [ -n "${BACKUP_OFFSITE_REMOTE:-}" ]; then
  "$RCLONE" copyto "$out" "$BACKUP_OFFSITE_REMOTE/$archive"
  "$RCLONE" copyto "$BACKUP_DIR/$archive.sha256" "$BACKUP_OFFSITE_REMOTE/$archive.sha256"
  echo "[backup] uploaded archive to offsite remote $BACKUP_OFFSITE_REMOTE"
fi

# Retention: remove local archives older than N days, never touching the newest.
if [ "$BACKUP_RETENTION_DAYS" -gt 0 ]; then
  newest="$(ls -1t "$BACKUP_DIR"/elekeza-*.dump "$BACKUP_DIR"/elekeza-*.dump.enc 2>/dev/null | head -n 1 || true)"
  for f in "$BACKUP_DIR"/elekeza-*.dump "$BACKUP_DIR"/elekeza-*.dump.enc; do
    [ -e "$f" ] || continue
    [ "$f" = "$newest" ] && continue
    if [ -n "$(find "$f" -maxdepth 0 -mtime +"$BACKUP_RETENTION_DAYS" 2>/dev/null)" ]; then
      rm -f "$f" "$f.sha256"
      echo "[backup] retention removed old archive $f"
    fi
  done
fi

echo "[backup] OK"
