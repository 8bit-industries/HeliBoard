#!/usr/bin/env bash
# build-dotnet: the 'Build' step of action.yml.
#
# Builds the project given in Release, from the packages the Restore step
# restored.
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

# ── build ───────────────────────────────────────────────────────────────────
status=0
tool_start "dotnet build"
dotnet build "$project" --configuration Release --no-restore || status=$?
tool_end
exit "$status"
