#!/usr/bin/env bash
set -euo pipefail

# PostgreSQL backup script for direct Ubuntu / aaPanel installations (no Docker)
BACKUP_DIR="${BACKUP_DIR:-/var/backups/roomcare}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
DB_USER="${POSTGRES_USER:-roomcare}"
DB_NAME="${POSTGRES_DB:-roomcare}"

mkdir -p "$BACKUP_DIR"
STAMP=$(date -u +"%Y%m%d_%H%M%S")
OUT_FILE="$BACKUP_DIR/roomcare_${STAMP}.sql.gz"

pg_dump -U "$DB_USER" -h 127.0.0.1 "$DB_NAME" | gzip > "$OUT_FILE"
find "$BACKUP_DIR" -name "roomcare_*.sql.gz" -mtime +"$RETENTION_DAYS" -delete
echo "Backup created: $OUT_FILE"
