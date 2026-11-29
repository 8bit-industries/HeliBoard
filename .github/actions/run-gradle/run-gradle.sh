#!/usr/bin/env bash
# run-gradle: the 'Run' step of action.yml.
#
# Runs the task through the project's own wrapper, so the Gradle version is
# the project's. The extra arguments are split on whitespace, each one handed
# to Gradle as a word of its own and never read by a shell.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:.
task=${TASK:?}            # the Gradle task, e.g. assembleRelease
arguments=${ARGUMENTS-}   # extra arguments, space-separated; may be empty

# ── wrapper ─────────────────────────────────────────────────────────────────
if [ ! -x ./gradlew ]; then
  echo "::error::no executable gradlew in $(pwd)"
  exit 1
fi

# ── run ─────────────────────────────────────────────────────────────────────
read -r -a words <<< "$arguments"
exec ./gradlew "$task" "${words[@]}"
