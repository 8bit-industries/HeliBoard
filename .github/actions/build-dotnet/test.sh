#!/usr/bin/env bash
# build-dotnet: the 'Test' step of action.yml.
#
# Runs the tests of the project given, as the Build step built them, and
# writes their results as trx files to TestResults/ of the checkout, which
# the next step uploads.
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

# ── test ────────────────────────────────────────────────────────────────────
status=0
tool_start "dotnet test"
dotnet test "$project" --configuration Release --no-build --logger trx --results-directory TestResults \
  || status=$?
tool_end
exit "$status"
