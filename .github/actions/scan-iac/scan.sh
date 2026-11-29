#!/usr/bin/env bash
# scan-iac: the 'Scan configuration' step of action.yml.
#
# The repository's own .github/configs/iac-scanner.ignore when it has one,
# otherwise the shared default in .github/configs, beside these actions.
#
# The checks built into the pinned binary only: --skip-check-update keeps
# trivy from fetching a newer, unpinned bundle at run time. trivy takes
# one target, so each path is its own run and its own report; any
# failing run fails the step.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
runner_temp=${RUNNER_TEMP:?}         # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to

# ── paths and config ────────────────────────────────────────────────────────
# The paths Prepare wrote, and the repository's own
# .github/configs/<file> or, without one, the shared default.
mapfile -d '' -t paths < "$runner_temp/$(basename "$action_path").paths"
config=.github/configs/iac-scanner.ignore
if [ ! -f "$config" ]; then config="$action_path/../../configs/iac-scanner.ignore"; fi
echo "Config: $config"

# ── reports ─────────────────────────────────────────────────────────────────
# Where the SARIF goes, set as the step's output before the scanner
# runs, so the Report step finds it on a failure too.
reports="$runner_temp/$(basename "$action_path").reports"
mkdir -p "$reports"
echo "reports=${reports}" >> "$github_output"

# ── scan ────────────────────────────────────────────────────────────────────
# trivy config over each path in turn, one SARIF each; any failure
# fails the step after all have run.
status=0
for i in "${!paths[@]}"; do
  trivy config --skip-check-update --ignorefile "$config" \
    --severity HIGH,CRITICAL --exit-code 1 \
    --format sarif --output "$reports/iac-${i}.sarif" "${paths[i]}" || status=1
done
exit "$status"
