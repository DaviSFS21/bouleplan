# shellcheck shell=bash
# Sourced by the deploy and backup scripts. Always runs from the release directory.

bp_root=${BP_ROOT:-/srv/bouleplan}
release_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)

die() { echo "error: $*" >&2; exit 1; }

# Sets env, short (directory and project suffix) and env_dir from a GitHub environment name.
select_env() {
  env=${1:-}
  case "$env" in
    production) short=prod ;;
    staging) short=staging ;;
    *) die "unknown environment: '$env' (expected staging or production)" ;;
  esac
  env_dir=$bp_root/$short
  [[ -f $env_dir/.env ]] || die "$env_dir/.env is missing"
  cd "$release_dir" || die "cannot enter $release_dir"
}

# Exports the environment's defaults and .env, for the scripts that need APP_HOST and the like.
load_env() {
  set -a
  # shellcheck source=/dev/null
  . "deploy/app/defaults.$env.env"
  # shellcheck source=/dev/null
  . "$env_dir/.env"
  set +a
}

compose() {
  docker compose -p "bouleplan-$short" \
    -f compose.prod.yaml -f deploy/app/compose.server.yaml \
    --env-file "deploy/app/defaults.$env.env" --env-file "$env_dir/.env" "$@"
}
