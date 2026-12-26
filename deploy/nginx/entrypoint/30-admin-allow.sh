#!/bin/sh
# Writes the list of addresses that may reach the admin area. Without any, nobody can.
set -eu
out=/etc/nginx/admin-allow.conf
: > "$out"
# Only digits, letters, dots, colons and slashes, so that the value cannot add other settings.
for address in ${FUNDPULSE_ADMIN_ALLOW:-}; do
    case "$address" in
        *[!0-9a-fA-F.:/]*) echo "FUNDPULSE_ADMIN_ALLOW has something that is not an address: $address" >&2; exit 1 ;;
        */0) echo "FUNDPULSE_ADMIN_ALLOW must not open the admin area to everyone: $address" >&2; exit 1 ;;
    esac
    echo "allow $address;" >> "$out"
done
echo "deny all;" >> "$out"
