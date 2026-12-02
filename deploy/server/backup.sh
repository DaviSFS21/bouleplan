#!/usr/bin/env bash
# Nightly production backup: pg_dump, age encryption, upload to two S3-compatible remotes.
# Remotes `oci` and `r2` live in $backup_dir/rclone.conf; the other settings in $backup_dir/config.env.
set -euo pipefail

# shellcheck source=deploy/server/common.sh
. "$(dirname "${BASH_SOURCE[0]}")/common.sh"

backup_dir=$bp_root/backup
# shellcheck source=/dev/null
. "$backup_dir/config.env"
: "${AGE_RECIPIENT:?set AGE_RECIPIENT in $backup_dir/config.env}"
: "${OCI_BUCKET:?set OCI_BUCKET in $backup_dir/config.env}"
: "${R2_BUCKET:?set R2_BUCKET in $backup_dir/config.env}"
export RCLONE_CONFIG=$backup_dir/rclone.conf

select_env production

umask 077
name=bouleplan-$(date -u +%Y%m%dT%H%M%SZ).dump.age
tmp=$(mktemp -d "$backup_dir/tmp.XXXXXX")
trap 'rm -rf "$tmp"' EXIT

# shellcheck disable=SC2016 # the variables expand inside the container
compose exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -Fc "$POSTGRES_DB"' | age -r "$AGE_RECIPIENT" -o "$tmp/$name"
[[ -s $tmp/$name ]] || die "the encrypted dump is empty"

# Weeks start on Sunday and months on day 1, in São Paulo time.
weekday=$(TZ=America/Sao_Paulo date +%u)
monthday=$(TZ=America/Sao_Paulo date +%d)

for remote in "oci:$OCI_BUCKET" "r2:$R2_BUCKET"; do
  rclone copyto "$tmp/$name" "$remote/daily/$name"
  [[ $weekday == 7 ]] && rclone copyto "$remote/daily/$name" "$remote/weekly/$name"
  [[ $monthday == 01 ]] && rclone copyto "$remote/daily/$name" "$remote/monthly/$name"
  # Listing first: a prefix that holds nothing yet is not an error worth failing the backup.
  for retention in daily:8d weekly:29d monthly:185d; do
    prefix=${retention%%:*}
    if rclone lsf "$remote/$prefix" > /dev/null 2>&1; then
      rclone delete --min-age "${retention#*:}" "$remote/$prefix"
    fi
  done
done
echo "backup $name uploaded to both remotes"
