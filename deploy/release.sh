#!/usr/bin/env bash
# Puts a version online:   deploy/release.sh [branch, tag or commit]     default: origin/main
# Goes back by one:        deploy/release.sh --back
# When the new version does not start or fails the smoke test, the version before it is started again.
source "$(dirname "$0")/lib.sh"

start_version() {
    export FUNDPULSE_VERSION=$1
    compose up --detach --no-build --remove-orphans --wait --wait-timeout 300
}

smoke_test() {
    "$deploy_dir/smoke-test.sh" "https://$(required_setting FUNDPULSE_DOMAIN)" "$(required_setting FUNDPULSE_ENVIRONMENT)"
}

go_back() {
    local version=$1
    git checkout --quiet --detach "$version"
    if ! start_version "$version" || ! smoke_test; then
        fail "$version does not work either. See Recovery in docs/DEPLOYMENT_GUIDE.md"
    fi
}

# Bash reads a script while it runs, and the checkout can change this file. A function is read completely first.
main() {
    exec 9> "$state_dir/release.lock"
    flock --nonblock 9 || fail "Another release is running"
    cd "$deploy_dir/.."
    [[ -z $(git status --porcelain --untracked-files=no) ]] || fail "There are local changes in $(pwd)"

    local current previous
    current=$(current_version)
    previous=$(cat "$state_dir/previous" 2>/dev/null || true)

    if [[ ${1:-} == --back ]]; then
        [[ -n $previous ]] || fail "There is no earlier version"
        go_back "$previous"
        echo "$previous" > "$state_dir/current"
        rm "$state_dir/previous"
        echo "Online: $previous. Before: $current"
        return
    fi

    local name
    for name in FUNDPULSE_ENVIRONMENT FUNDPULSE_DOMAIN FUNDPULSE_OPERATOR_NAME FUNDPULSE_CONTACT_EMAIL FUNDPULSE_DB_PASSWORD FUNDPULSE_ADMIN_CODE_KEY; do
        required_setting "$name" > /dev/null
    done

    git fetch --quiet --tags origin
    git checkout --quiet --detach "${1:-origin/main}"
    local version
    version=$(git rev-parse --short=12 HEAD)
    echo "Building $version"
    FUNDPULSE_VERSION=$version compose build --pull

    if [[ -n $current ]]; then
        # The new version may change the schema.
        "$deploy_dir/backup.sh" before-release
    fi

    if start_version "$version" && smoke_test; then
        if [[ $version != "$current" ]]; then
            echo "$current" > "$state_dir/previous"
            echo "$version" > "$state_dir/current"
        fi
        echo "Online: $version"
        return
    fi

    [[ -n $current && $current != "$version" ]] || fail "$version did not pass, and there is no version to go back to"
    echo "$version did not pass. Going back to $current" >&2
    go_back "$current"
    fail "$version was not released. $current is online again"
}

main "$@"
exit
