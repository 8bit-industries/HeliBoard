#!/usr/bin/env bash
# scan-code: the 'Scan code' step of action.yml.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}    # this action's directory
runner_temp=${RUNNER_TEMP:?}           # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}       # file the step's outputs are appended to
step_summary=${GITHUB_STEP_SUMMARY:?}  # file the job summary is appended to

# ── rule packs and paths ────────────────────────────────────────────────────
# The packs and paths Prepare chose, as opengrep arguments; the packs
# also go to the job summary.
loaded=$(paste -sd ' ' "$runner_temp/scan-code.packs")
echo "Rule packs: \`${loaded}\`" >> "$step_summary"
mapfile -d '' -t paths < "$runner_temp/$(basename "$action_path").paths"
rules="$runner_temp/scan-code-rules"
config=()
while IFS= read -r pack; do
  config+=(--config "$rules/$pack")
done < "$runner_temp/scan-code.packs"

# ── ignore file ─────────────────────────────────────────────────────────────
# The repository's semgrepignore, or the shared default, put where opengrep
# reads it.
#
# opengrep reads its ignore file from the root of the checkout only,
# with no flag for another path: copy it there. A root .semgrepignore
# replaces opengrep's built-in ignores, which is why the default
# repeats them.
ignore=.github/configs/code-scanner.ignore
if [ ! -f "$ignore" ]; then ignore="$action_path/../../configs/code-scanner.ignore"; fi
echo "Config: $ignore"
if [ -f .semgrepignore ]; then
  echo "::warning file=.semgrepignore::replaced by ${ignore}; keep the repository's ignores in .github/configs/code-scanner.ignore"
fi
cp "$ignore" .semgrepignore

# ── reports ─────────────────────────────────────────────────────────────────
# Where the SARIF goes, set as the step's output before the scanner
# runs, so the Report step finds it on a failure too.
reports="$runner_temp/$(basename "$action_path").reports"
mkdir -p "$reports"
echo "reports=${reports}" >> "$github_output"

# ── scan ────────────────────────────────────────────────────────────────────
# opengrep over the paths with the packs; its exit status is kept for
# the end, so the rule ids are fixed first.
#
# --exclude .semgrepignore: the copy is this action's doing, and the
# generic pack's changed-semgrepignore rule would fire on it.
status=0
opengrep scan --error --exclude .semgrepignore "${config[@]}" \
  --sarif-output "$reports/code.sarif" -- "${paths[@]}" || status=$?

# ── rule ids ────────────────────────────────────────────────────────────────
# Shortened to the rule's own name.
#
# opengrep names a rule after its file's path, the rules checkout
# included: strip that, so a rule reads e.g.
# bash.lang.correctness.unquoted-variable-expansion-in-command.
if [ -f "$reports/code.sarif" ]; then
  prefix="$(printf '%s' "$rules" | sed 's|^/||; s|/|.|g')."
  jq --arg p "$prefix" '
    (.runs[].results[]?.ruleId, .runs[].tool.driver.rules[]?.id) |= ltrimstr($p)
  ' "$reports/code.sarif" > "$reports/code.sarif.tmp"
  mv "$reports/code.sarif.tmp" "$reports/code.sarif"
fi
exit "$status"
