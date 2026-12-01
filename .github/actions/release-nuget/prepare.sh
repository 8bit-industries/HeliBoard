#!/usr/bin/env bash
# release-nuget: the 'Prepare' step of action.yml.
#
# First, so the heading is the first thing in the log: it draws it, under
# it the inputs the publish was called with, the version and the feed. It
# stops when the project is not one dotnet can pack, before the SDK is
# fetched, and works out the version argument for the Pack step:
#
#   tag v1.2.3      -p:Version=1.2.3
#   anything else   -p:VersionSuffix=ci.<run number>, after the project's
#                   own VersionPrefix
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to
ref=${GITHUB_REF:?}                  # the ref of the run, refs/tags/v1.2.3 for a tag
ref_name=${GITHUB_REF_NAME:?}        # its short name, v1.2.3
run_number=${GITHUB_RUN_NUMBER:?}    # the run's number, for a CI version
project=${PROJECT?}                  # input `project`
dotnet_version=${DOTNET_VERSION?}    # input `dotnet-version`
feed_url=${FEED_URL:?}               # the NuGet feed the packages go to
token_given=${TOKEN_GIVEN:?}         # input `token`, never its value: default (the job's own), given or none

# ── defaults ────────────────────────────────────────────────────────────────
# The same as its `default:` in action.yml, which prepare.bats holds it to.
# A value equal to it is marked in the heading.
default_dotnet_version=10.0.x

# ── helpers ─────────────────────────────────────────────────────────────────
# box, inputs and info, which draw the heading.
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

# ── token ───────────────────────────────────────────────────────────────────
# Named in the heading for whose it is, and never shown: this step is not
# given it. The job's own is the input's default.
case "$token_given" in
  default) token=$(mark "the job's own" "(default)") ;;
  given) token="one the caller gave" ;;
  none) token="none" ;;
  # Not shown: handed the input itself by mistake, it would be the token.
  *) echo "::error::TOKEN_GIVEN must be default, given or none; what it holds instead is not shown"; exit 2 ;;
esac

# ── version ─────────────────────────────────────────────────────────────────
if [[ "$ref" == refs/tags/v* ]]; then
  version_argument="-p:Version=${ref_name#v}"
  version="${ref_name#v}"
else
  version_argument="-p:VersionSuffix=ci.${run_number}"
  version="<VersionPrefix>-ci.${run_number}"
fi

# ── heading ─────────────────────────────────────────────────────────────────
# The 8bit industries box, the inputs and what was worked out under it, and
# a blank line.
box "8bit industries" "📦 NUGET PUBLISHER" "dotnet ${dotnet_version} · ${project} · ${version}"
inputs project "$project" \
  dotnet-version "$(mark_default "$dotnet_version" "$default_dotnet_version")" \
  token "$token"
info version "$version" feed "$feed_url"
echo # a blank line closes the heading

# ── outputs ─────────────────────────────────────────────────────────────────
# For the Pack step: the version, as one argument of dotnet pack.
echo "version-argument=${version_argument}" >> "$github_output"
