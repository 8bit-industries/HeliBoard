#!/usr/bin/env bash
# scan-images: the 'Install scanner' step of action.yml.
#
# The release binary, checked against the pinned sha256 before it is
# installed.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
runner_temp=${RUNNER_TEMP:?}         # the runner's scratch directory
grype_version=${GRYPE_VERSION:?}     # pinned grype release
grype_sha256=${GRYPE_SHA256:?}       # sha256 of its release asset

# ── install ─────────────────────────────────────────────────────────────────
# Download the release asset, check it against the pinned sha256 and
# install it, folded into one log group.
echo "::group::Install grype"
download="$runner_temp/$(basename "$action_path").download"
curl -sSfL -o "$download" \
  "https://github.com/anchore/grype/releases/download/v${grype_version}/grype_${grype_version}_linux_amd64.tar.gz"
echo "${grype_sha256}  ${download}" | sha256sum --check --strict
tar -xzf "$download" -C /usr/local/bin grype
echo "::endgroup::"
