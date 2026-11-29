#!/usr/bin/env bash
# scan-code: the 'Install rules' step of action.yml.
#
# opengrep ships no rules. opengrep-rules is the LGPL-2.1 snapshot of
# semgrep-rules from before Semgrep's licence change, fetched at a pinned
# commit: a commit id is its own checksum. Its licence carries the
# Commons Clause, which forbids selling the rules, not running them.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
runner_temp=${RUNNER_TEMP:?}    # the runner's scratch directory
rules_commit=${RULES_COMMIT:?}  # opengrep-rules commit to fetch

# ── fetch ───────────────────────────────────────────────────────────────────
# opengrep-rules at the pinned commit, checked to be that commit.
echo "::group::Install rules"
rules="$runner_temp/scan-code-rules"
git init -q "$rules"
git -C "$rules" fetch -q --depth 1 https://github.com/opengrep/opengrep-rules "$rules_commit"
git -C "$rules" -c advice.detachedHead=false checkout -q FETCH_HEAD
test "$(git -C "$rules" rev-parse HEAD)" = "$rules_commit"

# ── trim ────────────────────────────────────────────────────────────────────
# Rules known to fail on how these actions are called, removed.
#
# Pinning of actions is `🛡️ scan / 📜 workflows`' audit, which knows the shared
# actions are called at @main on purpose. This rule does not, and would
# fail on every one of them.
rm "$rules/yaml/github-actions/security/third-party-action-not-pinned-to-commit-sha.yml"
echo "::endgroup::"
