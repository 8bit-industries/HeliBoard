#!/usr/bin/env bash
# scan-iac: the 'Prepare' step of action.yml.
#
# First, so the heading is the first thing in the log: it draws it, under
# it the inputs the scan was called with.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
runner_temp=${RUNNER_TEMP:?}         # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to
input_paths=${PATHS?}                # input `paths`: one per line, empty means the checkout
trivy_version=${TRIVY_VERSION:?}     # pinned trivy release
trivy_sha256=${TRIVY_SHA256:?}       # sha256 of its release asset

# ── defaults ────────────────────────────────────────────────────────────────
# What an empty input means: the same as its `default:` in action.yml, which
# prepare.bats holds it to. A value equal to it is marked in the heading.
default_paths=.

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
if [ ! -s "$paths" ]; then printf '%s\0' "$default_paths" > "$paths"; fi
count=$(tr -cd '\0' < "$paths" | wc -c)
if [ "$(tr -d '\0' < "$paths")" = . ] || [ "$(tr -d '\0' < "$paths")" = ./ ]; then
  scanning="scanning whole repository"
elif [ "$count" -eq 1 ]; then
  scanning="scanning 1 path"
else
  scanning="scanning ${count} paths"
fi

# ── files ───────────────────────────────────────────────────────────────────
# Fails before any download when the paths hold no file trivy config reads:
# Terraform, a Dockerfile, a Helm chart, or a YAML or JSON manifest of
# Kubernetes, CloudFormation or Azure Resource Manager, told by its top-level
# key. The scan was asked for, so finding nothing means its paths are wrong.
mapfile -d '' -t targets < "$paths"
found=0
while IFS= read -r -d '' file; do
  name="${file##*/}"
  case "$name" in
    *.tf | *.tf.json | *.tfvars | Dockerfile | Dockerfile.* | Containerfile | *.dockerfile | Chart.yaml)
      found=$((found + 1)) ;;
    *.yml | *.yaml | *.json)
      if grep -qE '^[[:space:]]*"?(apiVersion|AWSTemplateFormatVersion)"?[[:space:]]*:|schema\.management\.azure\.com' -- "$file" 2> /dev/null; then
        found=$((found + 1))
      fi ;;
  esac
done < <(git ls-files -z -- "${targets[@]}")
if [ "$found" -eq 0 ]; then
  echo "::error::no infrastructure as code under the paths: $(tr '\0' ' ' < "$paths")"
  exit 1
fi
if [ "$found" -eq 1 ]; then scanning="${scanning} · 1 file"; else scanning="${scanning} · ${found} files"; fi

# ── heading ─────────────────────────────────────────────────────────────────
# The 8bit industries box, the inputs and the configuration under it, and a
# blank line.
box "8bit industries" "IAC SCANNER" "trivy ${trivy_version} · ${scanning}"
inputs paths "$(mark_default "$(tr '\0' '\n' < "$paths")" "$default_paths")"
info config "$(mark_config iac-scanner.ignore)"
echo # a blank line closes the heading

# ── outputs ─────────────────────────────────────────────────────────────────
# For the later steps: the release to install, and for the report the
# tool and when the scan started.
echo "version=${trivy_version}" >> "$github_output"
echo "sha256=${trivy_sha256}" >> "$github_output"
echo "tool=trivy ${trivy_version}" >> "$github_output"
echo "started-at=$(date +%s)" >> "$github_output"
