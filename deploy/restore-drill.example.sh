#!/usr/bin/env bash
set -euo pipefail
umask 077
# Run only against a separate staging deployment with an encrypted filesystem.
test "$#" -eq 1 || { echo "Usage: RESTORE_DRILL_CONFIRM_STAGING=YES $0 <backup.dump>"; exit 2; }
test "${RESTORE_DRILL_CONFIRM_STAGING:-}" = YES || { echo "Refusing restore: confirm the separate staging Docker context first."; exit 2; }
archive="$1"
test -s "$archive"
test -s "$archive.sha256"
# Verify the archive bytes without interpreting arbitrary paths in the manifest.
read -r expected _ < "$archive.sha256"
[[ "$expected" =~ ^[[:xdigit:]]{64}$ ]]
actual="$(sha256sum -- "$archive" | cut -d " " -f 1)"
[[ "$actual" == "${expected,,}" ]] || { echo "Backup checksum mismatch"; exit 1; }
docker compose -f compose.production.yml exec -T db pg_restore --list < "$archive" >/dev/null
target="restore_check_$(date -u +%Y%m%d%H%M%S)_${RANDOM}"
docker compose -f compose.production.yml exec -T db createdb -U codewintage "$target"
success=false
cleanup() {
  if ! "$success"; then
    docker compose -f compose.production.yml exec -T db dropdb -U codewintage "$target" || true
  fi
}
trap cleanup EXIT
docker compose -f compose.production.yml exec -T db pg_restore --exit-on-error --no-owner --no-privileges -U codewintage -d "$target" < "$archive"
docker compose -f compose.production.yml exec -T db psql -v ON_ERROR_STOP=1 -U codewintage -d "$target" -c "SELECT count(*) AS migration_count FROM flyway_schema_history; SELECT count(*) AS account_count FROM accounts; SELECT count(*) AS project_count FROM active_projects;"
success=true
printf 'Restore tested in separate database: %s. Review and remove it manually when done.\n' "$target"
