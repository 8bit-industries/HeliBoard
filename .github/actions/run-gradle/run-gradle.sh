#!/usr/bin/env bash
# run-gradle: the 'Run' step of action.yml.
#
# Runs the task through the project's own wrapper, so the Gradle version is
# the project's. The extra arguments are split on whitespace, each one handed
# to Gradle as a word of its own and never read by a shell.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
task=${TASK:?}                       # the Gradle task, e.g. assembleRelease
arguments=${ARGUMENTS-}              # extra arguments, space-separated; may be empty

# ── helpers ─────────────────────────────────────────────────────────────────
# tool_start and tool_end, the lines around the tool's own output.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── wrapper ─────────────────────────────────────────────────────────────────
if [ ! -x ./gradlew ]; then
  echo "::error::no executable gradlew in $(pwd)"
  exit 1
fi

# ── run ─────────────────────────────────────────────────────────────────────
read -r -a words <<< "$arguments"
status=0
tool_start "gradlew ${task}"
./gradlew "$task" "${words[@]}" || status=$?
tool_end
exit "$status"
