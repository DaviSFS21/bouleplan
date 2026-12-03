#!/usr/bin/env bash
# Usage: deploy.sh <staging|production> <full commit sha>
# Runs on the server from the uploaded release directory.
set -euo pipefail

# shellcheck source=deploy/server/common.sh
. "$(dirname "${BASH_SOURCE[0]}")/common.sh"

select_env "${1:-}"
sha=${2:-}
[[ $sha =~ ^[0-9a-f]{40}$ ]] || die "expected a full 40-character commit sha, got '$sha'"

export API_IMAGE=${IMAGE_PREFIX:-ghcr.io/davisfs21/bouleplan}-api:sha-$sha
export WEB_IMAGE=${IMAGE_PREFIX:-ghcr.io/davisfs21/bouleplan}-web:sha-$sha

load_env
: "${APP_HOST:?set APP_HOST in $env_dir/.env}"

compose pull
compose up -d --no-build --remove-orphans --wait --wait-timeout 300

edge_dir=$bp_root/edge
site=$edge_dir/config/sites/$env.caddy
new_site=$(mktemp "$edge_dir/config/sites/.$env.XXXXXX")
trap 'rm -f "$new_site"' EXIT
deploy/edge/render-site.sh "$env" "$APP_HOST" "$EDGE_ALIAS" > "$new_site"
chmod 644 "$new_site"

if ! cmp -s "$new_site" "$site" 2>/dev/null; then
  [[ -f $site ]] && cp "$site" "$new_site.bak"
  mv "$new_site" "$site"
  # A failed reload keeps the running config; put the previous site file back so the next one works.
  if ! docker compose -f "$edge_dir/compose.yaml" exec -T caddy caddy reload --config /etc/caddy/Caddyfile; then
    if [[ -f $new_site.bak ]]; then mv "$new_site.bak" "$site"; else rm -f "$site"; fi
    die "Caddy rejected the site file for $env; the previous one was restored"
  fi
  rm -f "$new_site.bak"
fi

docker image prune --all --force --filter "until=168h" > /dev/null
echo "deployed $sha to $env"
