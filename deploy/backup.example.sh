#!/usr/bin/env bash
set -euo pipefail
umask 077
# Run from the repository root on the deployment host. The filesystem must be
# encrypted; upload completed archives and their checksums to private off-host storage.
mkdir -p backups
tmp="$(mktemp backups/.codewintage-$(date -u +%Y%m%dT%H%M%SZ)-XXXXXX)"
checksum_tmp="$tmp.sha256.partial"
trap 'rm -f -- "$tmp" "$checksum_tmp"' EXIT
dest="backups/${tmp#backups/.}.dump"
docker compose -f compose.production.yml exec -T db sh -c 'pg_dump -Fc -U "$POSTGRES_USER" "$POSTGRES_DB"' > "$tmp"
test -s "$tmp"
# Reject incomplete or unreadable archives before labeling them as backups.
docker compose -f compose.production.yml exec -T db pg_restore --list < "$tmp" >/dev/null
hash="$(sha256sum -- "$tmp" | cut -d " " -f 1)"
printf '%s  %s\n' "$hash" "$(basename -- "$dest")" > "$checksum_tmp"
mv -- "$tmp" "$dest"
mv -- "$checksum_tmp" "$dest.sha256"
printf 'Backup created: %s\n' "$dest"
