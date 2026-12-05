#!/usr/bin/env bash
# Runs the end-to-end suite the way CI does: production images, compose.prod.yaml + compose.ci.yaml, then Playwright.
# Usage: scripts/run-e2e.sh [playwright arguments]    KEEP_STACK=1 leaves the stack running afterwards.
# Needs Docker, Node.js and pnpm, and free host ports 3000, 5432, 8025 and 9099.
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

# Throwaway values for a throwaway database, as in the CI e2e job.
export DB_NAME=bouleplan DB_USERNAME=bouleplan DB_PASSWORD=e2e-password
export BOULEPLAN_OWNER_EMAIL=owner@example.test APP_BASE_URL=http://localhost:3000
export SMTP_HOST=mailpit SMTP_FROM='Bouleplan <no-reply@example.test>'
export COMPOSE_FILE=compose.prod.yaml:compose.ci.yaml COMPOSE_PROJECT_NAME=bouleplan-e2e
export NEXT_TELEMETRY_DISABLED=1

cleanup() {
  if [[ ${KEEP_STACK:-0} != 1 ]]; then docker compose down --volumes --remove-orphans; fi
}
trap cleanup EXIT

docker compose build
docker compose up -d --no-build --wait --wait-timeout 180

cd web
pnpm install --frozen-lockfile
pnpm exec playwright install chromium
E2E_DATABASE_URL="postgresql://$DB_USERNAME:$DB_PASSWORD@localhost:5432/$DB_NAME" \
  MAILPIT_URL=http://localhost:8025 \
  E2E_OWNER_EMAIL="$BOULEPLAN_OWNER_EMAIL" \
  pnpm e2e "$@"
