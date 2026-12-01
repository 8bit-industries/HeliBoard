#!/usr/bin/env bash
# scan-images: the 'Scan images' step of action.yml.
#
# The repository's own .github/configs/image-scanner.yaml when it has one,
# otherwise the shared default in .github/configs, beside these actions.
# What fails the scan lives there too: fail-on-severity and only-fixed.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
runner_temp=${RUNNER_TEMP:?}         # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to
tool=${TOOL:-grype}  # tool and version, for the line above its output; its name when unset

# ── helpers ─────────────────────────────────────────────────────────────────
# tool_start and tool_end, the lines around the tool's own output.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── config ──────────────────────────────────────────────────────────────────
# The repository's own .github/configs/<file>, otherwise the shared default.
config=.github/configs/image-scanner.yaml
if [ ! -f "$config" ]; then config="$action_path/../../configs/image-scanner.yaml"; fi
echo "Config: $config"

# ── reports ─────────────────────────────────────────────────────────────────
# Where the SARIF goes, set as the step's output before the scanner
# runs, so the Report step finds it on a failure too.
reports="$runner_temp/$(basename "$action_path").reports"
mkdir -p "$reports"
echo "reports=${reports}" >> "$github_output"

# ── scan ────────────────────────────────────────────────────────────────────
# grype over the image the earlier step downloaded: a table in the log,
# SARIF for the report.
status=0
tool_start "$tool"
grype --config "$config" -o table -o "sarif=$reports/images.sarif" \
  "docker-archive:$runner_temp/scan-images/image.tar" || status=$?
tool_end
exit "$status"
