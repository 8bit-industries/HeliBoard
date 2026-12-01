#!/usr/bin/env bash
# release-nuget: the 'Push' step of action.yml.
#
# Pushes every package in artifacts/ to the feed, skipping a version the
# feed has already, so a run that is retried does not fail on what it
# pushed the first time.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
feed_url=${FEED_URL:?}               # the NuGet feed
api_key=${NUGET_API_KEY:?}           # input `token`, allowed packages: write

# ── helpers ─────────────────────────────────────────────────────────────────
# tool_start and tool_end, the lines around the tool's own output.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── push ────────────────────────────────────────────────────────────────────
# The glob is dotnet's to expand, not the shell's.
status=0
tool_start "dotnet nuget push"
dotnet nuget push "artifacts/*.nupkg" --source "$feed_url" --api-key "$api_key" --skip-duplicate || status=$?
tool_end
exit "$status"
