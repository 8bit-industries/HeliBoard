#!/usr/bin/env bash
# scan-secrets: the 'Scan history' step of action.yml.
#
# The repository's own .github/configs/gitleaks.toml when it has one,
# otherwise the shared default in .github/configs, beside these actions.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
runner_temp=${RUNNER_TEMP:?}         # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to

# ── config ──────────────────────────────────────────────────────────────────
# The repository's own .github/configs/<file>, otherwise the shared default.
config=.github/configs/gitleaks.toml
if [ ! -f "$config" ]; then config="$action_path/../../configs/gitleaks.toml"; fi
echo "Config: $config"

# ── reports ─────────────────────────────────────────────────────────────────
# Where the SARIF goes, set as the step's output before the scanner
# runs, so the Report step finds it on a failure too.
reports="$runner_temp/$(basename "$action_path").reports"
mkdir -p "$reports"
echo "reports=${reports}" >> "$github_output"

# ── scan ────────────────────────────────────────────────────────────────────
# gitleaks over the whole git history, secrets redacted.
gitleaks git --config "$config" --redact --verbose --exit-code 1 \
  --report-format sarif --report-path "$reports/secrets.sarif"
