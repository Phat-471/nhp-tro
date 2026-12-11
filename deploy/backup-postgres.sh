#!/usr/bin/env bash
set -euo pipefail

# Daily compressed PostgreSQL backup for NHP Tro VPS (low disk footprint, retains 7 days)
ENV_FILE="${1:-/www/wwwroot/nhp-tro/.env}"
BACKUP_DIR="${2:-/www/wwwroot/nhp-tro/backups/postgres}"
RETENTION_DAYS="${3:-7}"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Env file not found: $ENV_FILE" >&2
  exit 1
fi

set -a
# shellcheck source=/dev/null
source "$ENV_FILE"
set +a

if [[ -z "${DATABASE_URL:-}" ]]; then
  echo "DATABASE_URL is not set in $ENV_FILE" >&2
  exit 1
fi

mkdir -p "$BACKUP_DIR"
STAMP="$(date -u +%Y%m%d-%H%M%S)"
OUT_FILE="$BACKUP_DIR/nhptro-$STAMP.sql.gz"
TMP_FILE="$OUT_FILE.tmp"

pg_dump "$DATABASE_URL" --no-owner --no-privileges | gzip -c > "$TMP_FILE"
mv "$TMP_FILE" "$OUT_FILE"
chmod 600 "$OUT_FILE"

find "$BACKUP_DIR" -type f -name 'nhptro-*.sql.gz' -mtime +"$RETENTION_DAYS" -delete
echo "Backup saved: $OUT_FILE"
