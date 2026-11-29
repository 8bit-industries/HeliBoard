#!/usr/bin/env bash
# scan-workflows: the 'Install scanner' step of action.yml.
#
# The release binary, checked against the pinned sha256 before it is
# installed.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
runner_temp=${RUNNER_TEMP:?}         # the runner's scratch directory
zizmor_version=${ZIZMOR_VERSION:?}   # pinned zizmor release
zizmor_sha256=${ZIZMOR_SHA256:?}     # sha256 of its release asset

# ── install ─────────────────────────────────────────────────────────────────
# Download the release asset, check it against the pinned sha256 and
# install it, folded into one log group.
echo "::group::Install zizmor"
download="$runner_temp/$(basename "$action_path").download"
curl -sSfL -o "$download" \
  "https://github.com/zizmorcore/zizmor/releases/download/v${zizmor_version}/zizmor-x86_64-unknown-linux-gnu.tar.gz"
echo "${zizmor_sha256}  ${download}" | sha256sum --check --strict
tar -xzf "$download" -C /usr/local/bin zizmor
echo "::endgroup::"
