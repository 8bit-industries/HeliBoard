#!/usr/bin/env bash
# scan-secrets: the 'Prepare' step of action.yml.
#
# First, so the heading is the first thing in the log: it draws it, under
# it the inputs the scan was called with.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}     # this action's directory
github_output=${GITHUB_OUTPUT:?}        # file the step's outputs are appended to
gitleaks_version=${GITLEAKS_VERSION:?}  # pinned gitleaks release
gitleaks_sha256=${GITLEAKS_SHA256:?}    # sha256 of its release asset

# ── helpers ─────────────────────────────────────────────────────────────────
# box and inputs, which draw the heading.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── heading ─────────────────────────────────────────────────────────────────
# The 8bit industries box, the inputs under it, and a blank line.
box "8bit industries" "SECRETS SCANNER" "gitleaks ${gitleaks_version} · full git history"
echo # a blank line closes the heading

# ── outputs ─────────────────────────────────────────────────────────────────
# For the later steps: the release to install, and for the report the
# tool and when the scan started.
echo "version=${gitleaks_version}" >> "$github_output"
echo "sha256=${gitleaks_sha256}" >> "$github_output"
echo "tool=gitleaks ${gitleaks_version}" >> "$github_output"
echo "started-at=$(date +%s)" >> "$github_output"
