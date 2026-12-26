# shellcheck shell=bash
# Shared by the scripts in this folder. Not started by itself.
set -Eeuo pipefail

deploy_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
env_file=${FUNDPULSE_ENV_FILE:-$deploy_dir/.env}
state_dir=${FUNDPULSE_STATE_DIR:-$deploy_dir/state}

fail() {
    echo "$(basename "$0"): $*" >&2
    exit 1
}

# Reads one value the way Docker Compose does for simple lines. The file is never run as a script.
setting() {
    local value
    value=$(sed -n "s/^$1=//p" "$env_file" | tail -n 1)
    value=${value#[\"\']}
    value=${value%[\"\']}
    [[ $value == REPLACE_WITH_* ]] && value=
    printf '%s' "${value:-${2:-}}"
}

required_setting() {
    local value
    value=$(setting "$1")
    [[ -n $value ]] || fail "$1 is not set in $env_file"
    printf '%s' "$value"
}

compose() {
    FUNDPULSE_VERSION=${FUNDPULSE_VERSION:-$(current_version none)} docker compose --env-file "$env_file" -f "$deploy_dir/compose.yaml" "$@"
}

current_version() {
    cat "$state_dir/current" 2>/dev/null || printf '%s' "${1:-}"
}

# A command with the PostgreSQL client. Its settings come from the environment of the container.
database_tool() {
    compose --profile tools run --rm --no-deps -T tools "$@"
}

[[ -r $env_file ]] || fail "$env_file is missing. Copy deploy/.env.example"
mkdir -p "$state_dir"
