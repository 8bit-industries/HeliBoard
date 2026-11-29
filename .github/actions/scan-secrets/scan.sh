#!/usr/bin/env bash
# scan-secrets: the 'Scan history' step of action.yml.
#
# The repository's own .github/configs/secrets-scanner.toml when it has one,
# otherwise the shared default in .github/configs, beside these actions.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
runner_temp=${RUNNER_TEMP:?}         # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to

# ── paths ───────────────────────────────────────────────────────────────────
# The paths Prepare wrote, as the pathspecs of the one --log-opts string
# gitleaks splits on spaces: a path with a space cannot be given. Giving
# --log-opts replaces gitleaks' own (`--full-history --all`), so they are
# repeated: every branch and tag the checkout fetched is scanned.
mapfile -d '' -t paths < "$runner_temp/$(basename "$action_path").paths"
for path in "${paths[@]}"; do
  case "$path" in
    *[[:space:]]*) echo "::error::a path with a space cannot be scanned: '${path}'"; exit 2 ;;
  esac
done
log_opts="--full-history --all -- ${paths[*]}"

# ── config ──────────────────────────────────────────────────────────────────
# The repository's own .github/configs/<file>, otherwise the shared default.
config=.github/configs/secrets-scanner.toml
if [ ! -f "$config" ]; then config="$action_path/../../configs/secrets-scanner.toml"; fi
echo "Config: $config"

# ── reports ─────────────────────────────────────────────────────────────────
# Where the SARIF goes, set as the step's output before the scanner
# runs, so the Report step finds it on a failure too.
reports="$runner_temp/$(basename "$action_path").reports"
mkdir -p "$reports"
echo "reports=${reports}" >> "$github_output"

# ── scan ────────────────────────────────────────────────────────────────────
# gitleaks over the history of the paths, secrets redacted.
gitleaks git --config "$config" --redact --verbose --exit-code 1 --log-opts "$log_opts" \
  --report-format sarif --report-path "$reports/secrets.sarif"
