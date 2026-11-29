#!/usr/bin/env bash
# scan-code: the 'Install scanner' step of action.yml.
#
# The release binary, checked against the pinned sha256 before it is
# installed.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}     # this action's directory
runner_temp=${RUNNER_TEMP:?}            # the runner's scratch directory
opengrep_version=${OPENGREP_VERSION:?}  # pinned opengrep release
opengrep_sha256=${OPENGREP_SHA256:?}    # sha256 of its release asset

# ── install ─────────────────────────────────────────────────────────────────
# Download the release asset, check it against the pinned sha256 and
# install it, folded into one log group.
echo "::group::Install opengrep"
download="$runner_temp/$(basename "$action_path").download"
curl -sSfL -o "$download" \
  "https://github.com/opengrep/opengrep/releases/download/v${opengrep_version}/opengrep_manylinux_x86"
echo "${opengrep_sha256}  ${download}" | sha256sum --check --strict
install -m 0755 "$download" /usr/local/bin/opengrep
echo "::endgroup::"
