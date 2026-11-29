#!/usr/bin/env bash
# scan-dependencies: the 'Prepare' step of action.yml.
#
# First, so the heading is the first thing in the log: it draws it, under
# it the inputs the scan was called with.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}           # this action's directory
runner_temp=${RUNNER_TEMP:?}                  # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}              # file the step's outputs are appended to
input_paths=${PATHS?}                         # input `paths`: one per line, empty means the checkout
osv_scanner_version=${OSV_SCANNER_VERSION:?}  # pinned osv-scanner release
osv_scanner_sha256=${OSV_SCANNER_SHA256:?}    # sha256 of its release asset

# ── helpers ─────────────────────────────────────────────────────────────────
# box and inputs, which draw the heading.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── paths ───────────────────────────────────────────────────────────────────
# Input `paths`, trimmed, NUL-separated into a file for scan.sh; the
# checkout when none is given. Counted for the heading.
paths="$runner_temp/$(basename "$action_path").paths"
: > "$paths"
while IFS= read -r line; do
  line="${line#"${line%%[![:space:]]*}"}"
  line="${line%"${line##*[![:space:]]}"}"
  if [ -n "$line" ]; then printf '%s\0' "$line" >> "$paths"; fi
done <<< "$input_paths"
if [ ! -s "$paths" ]; then printf '.\0' > "$paths"; fi
count=$(tr -cd '\0' < "$paths" | wc -c)
if [ "$(tr -d '\0' < "$paths")" = . ] || [ "$(tr -d '\0' < "$paths")" = ./ ]; then
  scanning="scanning whole repository"
elif [ "$count" -eq 1 ]; then
  scanning="scanning 1 path"
else
  scanning="scanning ${count} paths"
fi

# ── heading ─────────────────────────────────────────────────────────────────
# The 8bit industries box, the inputs under it, and a blank line.
box "8bit industries" "DEPENDENCY SCANNER" "osv-scanner ${osv_scanner_version} · ${scanning}"
inputs paths "$(tr '\0' '\n' < "$paths")"
echo # a blank line closes the heading

# ── outputs ─────────────────────────────────────────────────────────────────
# For the later steps: the release to install, and for the report the
# tool and when the scan started.
echo "version=${osv_scanner_version}" >> "$github_output"
echo "sha256=${osv_scanner_sha256}" >> "$github_output"
echo "tool=osv-scanner ${osv_scanner_version}" >> "$github_output"
echo "started-at=$(date +%s)" >> "$github_output"
