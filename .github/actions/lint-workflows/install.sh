#!/usr/bin/env bash
# lint-workflows: the 'Install linter' step of action.yml.
#
# The release binaries of actionlint and of the shellcheck it runs on each
# `run:`, each checked against its pinned sha256 before it is installed.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}        # this action's directory
runner_temp=${RUNNER_TEMP:?}               # the runner's scratch directory
actionlint_version=${ACTIONLINT_VERSION:?} # pinned actionlint release
actionlint_sha256=${ACTIONLINT_SHA256:?}   # sha256 of its release asset
shellcheck_version=${SHELLCHECK_VERSION:?} # pinned shellcheck release
shellcheck_sha256=${SHELLCHECK_SHA256:?}   # sha256 of its release asset

# ── install ─────────────────────────────────────────────────────────────────
# Download each release asset, check it against the pinned sha256 and
# install the binary from it, each folded into one log group. The runner's
# own shellcheck is replaced, so actionlint runs the pinned one.
echo "::group::Install actionlint"
download="$runner_temp/$(basename "$action_path").download"
"$action_path/../../scripts/download.sh" \
  "https://github.com/rhysd/actionlint/releases/download/v${actionlint_version}/actionlint_${actionlint_version}_linux_amd64.tar.gz" \
  "$actionlint_sha256" "$download"
tar -xzf "$download" -C /usr/local/bin actionlint
actionlint -version
echo "::endgroup::"

# In the archive the binary is at shellcheck-v<version>/shellcheck.
echo "::group::Install shellcheck"
"$action_path/../../scripts/download.sh" \
  "https://github.com/koalaman/shellcheck/releases/download/v${shellcheck_version}/shellcheck-v${shellcheck_version}.linux.x86_64.tar.gz" \
  "$shellcheck_sha256" "$download"
tar -xzf "$download" -C /usr/local/bin --strip-components=1 "shellcheck-v${shellcheck_version}/shellcheck"
shellcheck --version
echo "::endgroup::"
