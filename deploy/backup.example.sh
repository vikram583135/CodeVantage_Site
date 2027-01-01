#!/usr/bin/env bash
set -euo pipefail
umask 077
# Run from the repository root on the deployment host. Keep backups encrypted and off-host.
mkdir -p backups
dest="backups/codewintage-$(date -u +%Y%m%dT%H%M%SZ).dump"
tmp="${dest}.partial"
docker compose -f compose.production.yml exec -T db sh -c 'pg_dump -Fc -U "$POSTGRES_USER" "$POSTGRES_DB"' > "$tmp"
test -s "$tmp"
mv "$tmp" "$dest"
sha256sum "$dest" > "${dest}.sha256"
printf 'Backup created: %s\n' "$dest"
