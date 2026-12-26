#!/usr/bin/env bash
# Makes or replaces an admin account:  deploy/admin-account.sh save NAME OPERATOR|VIEWER
# Closes one:                          deploy/admin-account.sh disable NAME
# The password and the secret of the one-time codes are asked for, so that they are in no history and no file.
source "$(dirname "$0")/lib.sh"

action=${1:-} username=${2:-} role=${3:-}
[[ $action =~ ^(save|disable)$ && -n $username ]] || fail "Use: admin-account.sh save NAME OPERATOR|VIEWER, or disable NAME"
version=$(current_version)
[[ -n $version ]] || fail "No version is online"

export FUNDPULSE_VERSION=$version FUNDPULSE_ADMIN_ACCOUNT_USERNAME=$username
if [[ $action == save ]]; then
    [[ $role =~ ^(OPERATOR|VIEWER)$ ]] || fail "The role is OPERATOR or VIEWER"
    read -rsp 'Password, 14 to 72 characters: ' FUNDPULSE_ADMIN_ACCOUNT_PASSWORD; echo
    read -rsp 'Secret of the one-time codes, from: openssl rand 20 | base32   ' FUNDPULSE_ADMIN_ACCOUNT_CODE_SECRET; echo
    export FUNDPULSE_ADMIN_ACCOUNT_ACTION=SAVE FUNDPULSE_ADMIN_ACCOUNT_ROLE=$role
    export FUNDPULSE_ADMIN_ACCOUNT_PASSWORD FUNDPULSE_ADMIN_ACCOUNT_CODE_SECRET
else
    export FUNDPULSE_ADMIN_ACCOUNT_ACTION=DISABLE
fi

compose run --rm --no-deps --env "SPRING_PROFILES_ACTIVE=$(required_setting FUNDPULSE_ENVIRONMENT),admin-account" app
