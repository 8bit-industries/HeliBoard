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
# Where the rules are kept, as scan.sh reads them: the scratch directory on a
# runner; beside the binary on a machine, where .github/scripts/run-action.sh
# passes a directory that is kept between runs.
rules="${INSTALL_DIR:-$runner_temp}/scan-code-rules"
# The rule trimmed below.
trimmed=yaml/github-actions/security/third-party-action-not-pinned-to-commit-sha.yml

# ── git ─────────────────────────────────────────────────────────────────────
# The rules are a repository of their own, whatever a git hook hands down:
# its GIT_DIR, GIT_INDEX_FILE and the rest would override `git -C` and point
# at the repository being committed. The settings of `git -c` stay.
mapfile -t git_local < <(git rev-parse --local-env-vars | grep -vxE 'GIT_CONFIG_(PARAMETERS|COUNT)')
unset "${git_local[@]}" git_local

# ── installed ───────────────────────────────────────────────────────────────
# Nothing to do when the rules are already there: on a machine, from an
# earlier run. A runner starts without them. There means the pinned commit,
# with the trimmed rule removed and nothing else changed.
if [ -d "$rules/.git" ] \
  && [ "$(git -C "$rules" rev-parse HEAD 2> /dev/null)" = "$rules_commit" ] \
  && [ "$(git -C "$rules" status --porcelain 2> /dev/null)" = " D ${trimmed}" ]; then
  echo "opengrep-rules ${rules_commit} is installed in ${rules}"
  exit 0
fi

# ── fetch ───────────────────────────────────────────────────────────────────
# opengrep-rules at the pinned commit, checked to be that commit, in place
# of what another commit left there.
echo "::group::Install rules"
rm -rf "$rules"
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
rm "$rules/$trimmed"
echo "::endgroup::"
