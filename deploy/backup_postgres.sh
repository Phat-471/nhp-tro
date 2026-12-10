#!/usr/bin/env bash
set -euo pipefail

# Automated PostgreSQL backup script for Ubuntu VPS (cron-ready)
BACKUP_DIR="${BACKUP_DIR:-/var/backups/roomcare}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
CONTAINER_NAME="${CONTAINER_NAME:-roomcare-postgres}"
DB_USER="${POSTGRES_USER:-roomcare}"
DB_NAME="${POSTGRES_DB:-roomcare}"

mkdir -p "$BACKUP_DIR"
STAMP=$(date -u +"%Y%m%d_%H%M%S")
OUT_FILE="$BACKUP_DIR/roomcare_${STAMP}.sql.gz"

docker exec "$CONTAINER_NAME" pg_dump -U "$DB_USER" "$DB_NAME" | gzip > "$OUT_FILE"
find "$BACKUP_DIR" -name "roomcare_*.sql.gz" -mtime +"$RETENTION_DAYS" -delete
echo "Backup created: $OUT_FILE"
