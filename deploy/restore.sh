#!/usr/bin/env bash
# Tests a backup in a second database, which is removed again:  deploy/restore.sh test FILE KEY_FILE
# Replaces the database, and keeps the old one:                 deploy/restore.sh replace FILE KEY_FILE
# KEY_FILE is the private key of age. With - it is read from the input, so that it is never stored on the server.
source "$(dirname "$0")/lib.sh"

mode=${1:-} file=${2:-} key=${3:-}
[[ $mode =~ ^(test|replace)$ && -r $file && -n $key ]] || fail "Use: restore.sh test|replace FILE KEY_FILE"

name=$(setting FUNDPULSE_DB_NAME fundpulse)
stamp=$(date -u +%Y%m%d_%H%M%S)
copy=${name}_restore_$stamp

# Reads nothing from the input, which can be the private key.
sql() {
    database_tool psql --no-psqlrc --quiet --tuples-only --no-align --set ON_ERROR_STOP=1 --dbname "$1" --command "$2" < /dev/null
}

summary() {
    sql "$1" "SELECT 'schema version ' || (SELECT max(version::int) FROM flyway_schema_history WHERE success)
        || ', funds ' || (SELECT count(*) FROM scheme) || ', NAVs ' || (SELECT count(*) FROM official_nav)
        || ', prices ' || (SELECT count(*) FROM stock_price) || ', estimates ' || (SELECT count(*) FROM portfolio_estimate)
        || ', newest audit entry ' || coalesce((SELECT max(at)::text FROM admin_audit_entry), 'none')"
}

cleanup() {
    sql postgres "DROP DATABASE IF EXISTS \"$copy\"" || true
}

sql postgres "CREATE DATABASE \"$copy\""
trap cleanup EXIT
age --decrypt --identity "$key" "$file" \
    | database_tool pg_restore --exit-on-error --no-owner --no-privileges --dbname "$copy"
echo "Restored: $(summary "$copy")"

if [[ $mode == test ]]; then
    echo "The backup can be restored. The database in use was not touched"
    exit
fi

version=$(current_version)
[[ -n $version ]] || fail "No version is online"
export FUNDPULSE_VERSION=$version
old=${name}_before_$stamp
# From here on, the restored copy must stay whatever happens.
trap - EXIT
compose stop app
sql postgres "ALTER DATABASE \"$name\" RENAME TO \"$old\""
sql postgres "ALTER DATABASE \"$copy\" RENAME TO \"$name\""
compose up --detach --no-build --wait --wait-timeout 300
echo "The restored database is in use. The old one is still there as $old. Remove it when all is well"
