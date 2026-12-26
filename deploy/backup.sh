#!/usr/bin/env bash
# Makes one encrypted backup of the database and copies it away from the server.
source "$(dirname "$0")/lib.sh"

label=${1:-daily}
recipient=$(required_setting FUNDPULSE_BACKUP_RECIPIENT)
directory=$(setting FUNDPULSE_BACKUP_DIR /var/backups/fundpulse)
remote=$(setting FUNDPULSE_BACKUP_REMOTE)
keep_days=$(setting FUNDPULSE_BACKUP_KEEP_DAYS 7)
[[ $label =~ ^[a-z-]+$ ]] || fail "The label has only small letters and hyphens"
[[ $keep_days =~ ^[1-9][0-9]*$ ]] || fail "FUNDPULSE_BACKUP_KEEP_DAYS is not a number"

umask 077
mkdir -p "$directory"
file=$directory/fundpulse-$(date -u +%Y%m%dT%H%M%SZ)-$label.dump.age
trap 'rm -f "$file.part"' EXIT

# The database is never written to the disk without encryption.
database_tool pg_dump --format=custom --no-owner --no-privileges | age --recipient "$recipient" --output "$file.part"
mv "$file.part" "$file"

if [[ -n $remote ]]; then
    rclone copyto "$file" "$remote/$(basename "$file")"
    date -u +%s > "$state_dir/last-remote-backup"
else
    echo "FUNDPULSE_BACKUP_REMOTE is not set, so this backup is only on this server" >&2
fi

find "$directory" -maxdepth 1 -name 'fundpulse-*.dump.age' -mtime "+$keep_days" -delete
echo "Backup: $file, $(stat --format=%s "$file") bytes"
