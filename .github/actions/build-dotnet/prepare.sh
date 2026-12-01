#!/usr/bin/env bash
# build-dotnet: the 'Prepare' step of action.yml.
#
# First, so the heading is the first thing in the log: it draws it, with
# the inputs the build was called with under it. It stops when the project
# is not one dotnet can build, before the SDK is fetched.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
project=${PROJECT?}                  # input `project`
dotnet_version=${DOTNET_VERSION?}    # input `dotnet-version`

# ── defaults ────────────────────────────────────────────────────────────────
# The same as its `default:` in action.yml, which prepare.bats holds it to.
# A value equal to it is marked in the heading.
default_dotnet_version=10.0.x

# ── helpers ─────────────────────────────────────────────────────────────────
# box and inputs, which draw the heading.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── project ─────────────────────────────────────────────────────────────────
case "$project" in
  *.slnx | *.sln | *.csproj) ;;
  *) echo "::error::project must be a .slnx, .sln or .csproj, got '${project}'"; exit 1 ;;
esac
if [ ! -f "$project" ]; then
  echo "::error::project '${project}' not found in the repository"
  exit 1
fi

# ── heading ─────────────────────────────────────────────────────────────────
# The 8bit industries box, the inputs under it, and a blank line.
box "8bit industries" "🟣 DOTNET BUILDER" "dotnet ${dotnet_version} · ${project}"
inputs project "$project" \
  dotnet-version "$(mark_default "$dotnet_version" "$default_dotnet_version")"
echo # a blank line closes the heading
