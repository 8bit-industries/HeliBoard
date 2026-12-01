#!/usr/bin/env bash
# build-dotnet: the 'Restore' step of action.yml.
#
# Restores the packages of the project given, so the Build step needs no
# network.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
project=${PROJECT:?}                 # input `project`

# ── helpers ─────────────────────────────────────────────────────────────────
# tool_start and tool_end, the lines around the tool's own output.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── restore ─────────────────────────────────────────────────────────────────
status=0
tool_start "dotnet restore"
dotnet restore "$project" || status=$?
tool_end
exit "$status"
