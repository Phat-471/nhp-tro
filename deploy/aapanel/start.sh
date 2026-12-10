#!/usr/bin/env bash
set -euo pipefail

APP_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="$APP_DIR/.env"
BIN_FILE="$APP_DIR/roomcare-api"

if [ ! -f "$ENV_FILE" ]; then
  echo "Missing $ENV_FILE (copy from .env.example and set real DB/JWT/ADMIN secrets)."
  exit 1
fi

if [ ! -x "$BIN_FILE" ]; then
  echo "Missing executable $BIN_FILE. Download roomcare-api-linux-amd64 from GitHub Releases or compile backend/cmd/api."
  exit 1
fi

set -a
# shellcheck disable=SC1091
source "$ENV_FILE"
set +a

export GOMEMLIMIT="${GOMEMLIMIT:-128MiB}"
export GOGC="${GOGC:-50}"
export GOMAXPROCS="${GOMAXPROCS:-1}"

exec "$BIN_FILE"
