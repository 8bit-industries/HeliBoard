#!/usr/bin/env bash
# scan-dependencies: the 'Scan lockfiles' step of action.yml.
#
# The repository's own .github/configs/dependency-scanner.toml when it has one,
# otherwise the shared default in .github/configs, beside these actions.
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
config=.github/configs/dependency-scanner.toml
if [ ! -f "$config" ]; then config="$action_path/../../configs/dependency-scanner.toml"; fi
echo "Config: $config"

# ── reports ─────────────────────────────────────────────────────────────────
# Where the SARIF goes, set as the step's output before the scanner
# runs, so the Report step finds it on a failure too.
reports="$runner_temp/$(basename "$action_path").reports"
mkdir -p "$reports"
echo "reports=${reports}" >> "$github_output"

# ── scan ────────────────────────────────────────────────────────────────────
# osv-scanner over every lockfile under the paths. Finding no package at
# all is a failure: the scan was asked for, so its paths are wrong.
# osv-scanner exits 128 for that, and its other codes are kept as they are.
status=0
osv-scanner scan source --config "$config" --recursive \
  --format sarif --output-file "$reports/dependencies.sarif" -- "${paths[@]}" || status=$?
if [ "$status" -eq 128 ]; then
  echo "::error::no lockfile, or no package in one, under the paths: $(printf '%s ' "${paths[@]}")"
  exit 1
fi
exit "$status"
