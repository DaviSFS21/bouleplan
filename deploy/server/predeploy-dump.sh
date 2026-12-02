#!/usr/bin/env bash
# Usage: predeploy-dump.sh <full commit sha>
# Dumps the production database before a deploy. The dump stays local and unencrypted on purpose:
# the live database sits on the same disk, and a bad migration can be rolled back without the
# offline key.
set -euo pipefail

# shellcheck source=deploy/server/common.sh
. "$(dirname "${BASH_SOURCE[0]}")/common.sh"

select_env production
sha=${1:-}
[[ $sha =~ ^[0-9a-f]{40}$ ]] || die "expected a full 40-character commit sha, got '$sha'"

if ! compose ps --status running --services | grep -qx db; then
  echo "database is not running (first deploy?); no pre-deploy dump"
  exit 0
fi

dir=$env_dir/predeploy
mkdir -p "$dir"
umask 077
tmp=$(mktemp "$dir/.dump.XXXXXX")
trap 'rm -f "$tmp"' EXIT
# shellcheck disable=SC2016 # the variables expand inside the container
compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -Fc "$POSTGRES_DB"' > "$tmp"
[[ -s $tmp ]] || die "the dump is empty"
mv "$tmp" "$dir/$sha.dump"

# Keep the newest three.
find "$dir" -maxdepth 1 -name '*.dump' -printf '%T@ %p\n' | sort -rn | tail -n +4 | cut -d' ' -f2- \
  | xargs -r rm --
echo "pre-deploy dump saved to $dir/$sha.dump"
