#!/usr/bin/env bash
set -euo pipefail

# Lightweight VPS bootstrap for Ubuntu (0.5 vCPU / 1 GB RAM)
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEPLOY_DIR="$ROOT_DIR/deploy"
MIGRATIONS_DIR="$ROOT_DIR/backend/internal/database/migrations"

if [ ! -f "$DEPLOY_DIR/.env" ]; then
  echo "Missing $DEPLOY_DIR/.env (copy from $DEPLOY_DIR/.env.example and set real secrets first)."
  exit 1
fi

set -a
# shellcheck disable=SC1091
source "$DEPLOY_DIR/.env"
set +a

# Ensure swap exists on 1GB RAM VPS to prevent OOM during Docker build/runtime
if [ "$(swapon --show --noheadings | wc -l)" -eq 0 ]; then
  echo "Creating 1G /swapfile..."
  sudo fallocate -l 1G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

cd "$DEPLOY_DIR"
docker compose up -d --build

echo "Waiting for PostgreSQL readiness..."
until docker exec roomcare-postgres pg_isready -U "${POSTGRES_USER:-roomcare}" -d "${POSTGRES_DB:-roomcare}" >/dev/null 2>&1; do
  sleep 2
done

echo "Applying SQL migrations 0001 -> 0004..."
for f in \
  0001_init_core.up.sql \
  0002_billing.up.sql \
  0003_complete_mvp.up.sql \
  0004_app_releases_telemetry.up.sql; do
  echo "Running $f..."
  docker exec -i roomcare-postgres psql -v ON_ERROR_STOP=1 -U "${POSTGRES_USER:-roomcare}" -d "${POSTGRES_DB:-roomcare}" < "$MIGRATIONS_DIR/$f"
done

echo "Deployment complete. Check /healthz and /admin."
