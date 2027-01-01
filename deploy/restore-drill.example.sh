#!/usr/bin/env bash
set -euo pipefail
# Run on a separate staging deployment, never against the production database.
test "$#" -eq 1 || { echo "Usage: $0 <backup.dump>"; exit 2; }
test -s "$1"
target="restore_check_$(date -u +%Y%m%d%H%M%S)"
docker compose -f compose.production.yml exec -T db createdb -U codewintage "$target"
docker compose -f compose.production.yml exec -T db pg_restore --exit-on-error --no-owner -U codewintage -d "$target" < "$1"
docker compose -f compose.production.yml exec -T db psql -v ON_ERROR_STOP=1 -U codewintage -d "$target" -c "SELECT count(*) AS migration_count FROM flyway_schema_history; SELECT count(*) AS account_count FROM accounts; SELECT count(*) AS project_count FROM active_projects;"
printf 'Restore tested in separate database: %s. Review and remove it manually when done.\n' "$target"
