#!/usr/bin/env bash
# Docker Compose with the settings and the version of this server, for example: deploy/compose.sh ps
source "$(dirname "$0")/lib.sh"
compose "$@"
