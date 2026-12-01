#!/usr/bin/env bash
# release-nuget: the 'Pack' step of action.yml.
#
# Packs every packable project of the project given, in Release, into
# artifacts/ of the checkout, with the version argument Prepare worked out.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}         # this action's directory
project=${PROJECT:?}                        # input `project`
version_argument=${VERSION_ARGUMENT:?}      # -p:Version=… or -p:VersionSuffix=…, from Prepare

# ── helpers ─────────────────────────────────────────────────────────────────
# tool_start and tool_end, the lines around the tool's own output.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── pack ────────────────────────────────────────────────────────────────────
status=0
tool_start "dotnet pack"
dotnet pack "$project" --configuration Release --output artifacts "$version_argument" || status=$?
tool_end
exit "$status"
