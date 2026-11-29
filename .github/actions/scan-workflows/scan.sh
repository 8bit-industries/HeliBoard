#!/usr/bin/env bash
# scan-workflows: the 'Scan workflows' step of action.yml.
#
# The repository's own .github/configs/workflow-scanner.yaml when it has one,
# otherwise the shared default in .github/configs, beside these actions.
# Always passed explicitly: zizmor would otherwise look for a config
# relative to each path scanned, not the checkout.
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
config=.github/configs/workflow-scanner.yaml
if [ ! -f "$config" ]; then config="$action_path/../../configs/workflow-scanner.yaml"; fi
echo "Config: $config"

# ── reports ─────────────────────────────────────────────────────────────────
# Where the SARIF goes, set as the step's output before the scanner
# runs, so the Report step finds it on a failure too.
reports="$runner_temp/$(basename "$action_path").reports"
mkdir -p "$reports"
echo "reports=${reports}" >> "$github_output"

# ── online audits ───────────────────────────────────────────────────────────
# The online audits (ref-confusion, known-vulnerable-actions) read every
# repository a `uses:` names through the API, and zizmor stops at the
# first one the token cannot read. A repository's own token cannot read
# another private repository, such as the one this action comes from, so
# each named repository is tried first; when any is unreadable the online
# audits are left out and the log says which repositories were the cause.
mapfile -t files < <(
  for path in "${paths[@]}"; do
    if [ -f "$path" ]; then
      printf '%s\n' "$path"
    else
      find "$path" -type f \( -path '*/.github/workflows/*.yml' -o -path '*/.github/workflows/*.yaml' \
        -o -name action.yml -o -name action.yaml \) -not -path '*/.git/*'
    fi
  done
)
mapfile -t repos < <(
  if [ "${#files[@]}" -gt 0 ]; then
    sed -nE 's/^[[:space:]-]*uses:[[:space:]]*["'\'']?([A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+)[^@[:space:]]*@.*/\1/p' \
      "${files[@]}"
  fi | sort -u
)
unreadable=()
for repo in "${repos[@]}"; do
  if ! gh api "repos/$repo" --silent 2> /dev/null; then unreadable+=("$repo"); fi
done
online=()
if [ "${#unreadable[@]}" -gt 0 ]; then
  online=(--no-online-audits)
  echo "Online audits off, the token cannot read: ${unreadable[*]}"
fi

# ── scan ────────────────────────────────────────────────────────────────────
# zizmor over the paths, into SARIF.
zizmor --format sarif --min-severity low "${online[@]}" --config "$config" -- "${paths[@]}" \
  > "$reports/workflows.sarif"

# ── verdict ─────────────────────────────────────────────────────────────────
# Fail on any finding not suppressed in place.
#
# With --format sarif zizmor always exits 0, so the findings decide:
# any it reports (already at or above --min-severity) fail the scan.
found=$(jq '[.runs[].results[]? | select((.suppressions // []) | length == 0)] | length' \
  "$reports/workflows.sarif")
if [ "$found" -gt 0 ]; then exit 1; fi
