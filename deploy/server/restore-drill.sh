#!/usr/bin/env bash
# Restore drill. Reads the age identity from stdin (never written to disk), checks the newest daily
# dump on both remotes, restores it into a throwaway PostgreSQL container and runs sanity queries.
set -euo pipefail

backup_dir=/srv/bouleplan/backup
# shellcheck source=/dev/null
. "$backup_dir/config.env"
: "${OCI_BUCKET:?set OCI_BUCKET in $backup_dir/config.env}"
: "${R2_BUCKET:?set R2_BUCKET in $backup_dir/config.env}"
export RCLONE_CONFIG=$backup_dir/rclone.conf

die() { echo "error: $*" >&2; exit 1; }

identity=$(cat)
[[ $identity == *AGE-SECRET-KEY-* ]] || die "no age identity on stdin"

newest() { rclone lsf --files-only --format sp --separator ' ' "$1/daily" | sort -k2 | tail -n 1; }

oci_line=$(newest "oci:$OCI_BUCKET")
r2_line=$(newest "r2:$R2_BUCKET")
[[ -n $oci_line && -n $r2_line ]] || die "a remote holds no daily dump"
oci_size=${oci_line%% *}; oci_name=${oci_line#* }
r2_size=${r2_line%% *}; r2_name=${r2_line#* }
[[ $oci_name == "$r2_name" ]] || die "newest dumps differ: oci=$oci_name r2=$r2_name"
[[ $oci_size == "$r2_size" ]] || die "sizes differ for $oci_name: oci=$oci_size r2=$r2_size"

stamp=${oci_name#bouleplan-}; stamp=${stamp%%.*}
[[ $stamp =~ ^([0-9]{4})([0-9]{2})([0-9]{2})T([0-9]{2})([0-9]{2})([0-9]{2})Z$ ]] || die "unexpected dump name: $oci_name"
taken=$(date -u -d "${BASH_REMATCH[1]}-${BASH_REMATCH[2]}-${BASH_REMATCH[3]} ${BASH_REMATCH[4]}:${BASH_REMATCH[5]}:${BASH_REMATCH[6]}" +%s)
age_hours=$(( ($(date -u +%s) - taken) / 3600 ))
(( age_hours < 36 )) || die "newest dump is $age_hours hours old (limit 36)"
echo "newest dump: $oci_name ($oci_size bytes, $age_hours h old), identical on both remotes"

container=bouleplan-restore-drill-$$
cleanup() { docker rm -f "$container" > /dev/null 2>&1 || true; }
trap cleanup EXIT

docker run -d --name "$container" --memory 512m -e POSTGRES_PASSWORD=drill postgres:17-alpine > /dev/null
# TCP on loopback: the entrypoint's temporary init server listens on the socket only.
for _ in $(seq 1 30); do
  docker exec "$container" pg_isready -h 127.0.0.1 -U postgres > /dev/null 2>&1 && break
  sleep 2
done
docker exec "$container" pg_isready -h 127.0.0.1 -U postgres > /dev/null || die "the throwaway database did not start"

rclone cat "oci:$OCI_BUCKET/daily/$oci_name" \
  | age -d -i <(printf '%s\n' "$identity") \
  | docker exec -i "$container" pg_restore -U postgres -d postgres --exit-on-error --no-owner --no-privileges

psql_q() { docker exec "$container" psql -U postgres -d postgres -v ON_ERROR_STOP=1 -tA -c "$1"; }

version=$(psql_q "select version from flyway_schema_history where success and version is not null order by installed_rank desc limit 1")
users=$(psql_q "select count(*) from app_user")
[[ -n $version ]] || die "no successful Flyway migration in the restored database"
(( users >= 1 )) || die "app_user is empty"

echo "latest Flyway migration: V$version"
for table in app_user initiative epic task task_blocker scheduled_item calendar_event introspection; do
  echo "$table: $(psql_q "select count(*) from $table")"
done
echo "restore drill passed"
