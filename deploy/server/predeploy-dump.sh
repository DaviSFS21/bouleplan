#!/usr/bin/env bash
# Usage: predeploy-dump.sh <full commit sha>
# Dumps the production database before a deploy, to <UTC timestamp>-<sha>.dump, never overwriting. The dump stays local and unencrypted on purpose:
# the live database sits on the same disk, and a bad migration can be rolled back without the
# offline key.
set -euo pipefail

# shellcheck source=deploy/server/common.sh
. "$(dirname "${BASH_SOURCE[0]}")/common.sh"

select_env production
sha=${1:-}
[[ $sha =~ ^[0-9a-f]{40}$ ]] || die "expected a full 40-character commit sha, got '$sha'"

# Only a project without a database volume (first deploy) may skip the dump; any other failure aborts.
volume=$(docker volume ls --quiet \
  --filter "label=com.docker.compose.project=bouleplan-$short" --filter "label=com.docker.compose.volume=db-data")
if [[ -z $volume ]]; then
  echo "no database volume yet (first deploy); no pre-deploy dump"
  exit 0
fi
running=$(compose ps --status running --services) || die "docker compose ps failed"
grep -qx db <<< "$running" || die "the database volume exists but the db service is not running"

dir=$env_dir/predeploy
mkdir -p "$dir"
umask 077
dest=$dir/$(date -u +%Y%m%dT%H%M%SZ)-$sha.dump
[[ ! -e $dest ]] || die "$dest already exists"
tmp=$(mktemp "$dir/.dump.XXXXXX")
trap 'rm -f "$tmp"' EXIT
# shellcheck disable=SC2016 # the variables expand inside the container
compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -Fc "$POSTGRES_DB"' > "$tmp"
[[ -s $tmp ]] || die "the dump is empty"
mv -n "$tmp" "$dest"

# Names start with a UTC timestamp, so a name sort is a time sort; keep the newest five.
find "$dir" -maxdepth 1 -name '*.dump' | sort -r | tail -n +6 | xargs -r rm --
echo "pre-deploy dump saved to $dest"
