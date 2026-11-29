#!/usr/bin/env bash
# scan-code: the 'Prepare' step of action.yml.
#
# First, so the heading is the first thing in the log: it draws it, under
# it the inputs the scan was called with.
#
# The rule packs: those given as `languages`, or the ones the tracked
# files under `paths` need. Loading all twenty takes about 80 s; terraform
# and generic alone, about 35.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}     # this action's directory
runner_temp=${RUNNER_TEMP:?}            # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}        # file the step's outputs are appended to
input_paths=${PATHS?}                   # input `paths`: one per line, empty means the checkout
input_languages=${LANGUAGES?}           # input `languages`: empty means detect them
opengrep_version=${OPENGREP_VERSION:?}  # pinned opengrep release
opengrep_sha256=${OPENGREP_SHA256:?}    # sha256 of its release asset

# ── helpers ─────────────────────────────────────────────────────────────────
# box and inputs, which draw the heading. LC_ALL is set first, for the whole
# script: ${#…} then counts characters, not bytes, and the rule packs sort
# the same on every runner.
export LC_ALL=C.UTF-8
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

# ── rule packs ──────────────────────────────────────────────────────────────
# The packs given as `languages`, or detected from the extensions of
# the files git tracks under the paths, plus yaml and generic.
known=" bash c csharp dockerfile generic go html java javascript json kotlin php python ruby rust scala swift terraform typescript yaml "
declare -A packs=()
read -ra requested <<< "$(printf '%s' "$input_languages" | tr ',\n\t' '   ')"
if [ "${#requested[@]}" -gt 0 ]; then
  for pack in "${requested[@]}"; do
    case "$known" in
      *" $pack "*) packs[$pack]=1 ;;
      *) echo "::error::unknown language '${pack}', expected one of:${known}"; exit 1 ;;
    esac
  done
else
  packs[yaml]=1
  packs[generic]=1
  files="$runner_temp/scan-code-files"
  mapfile -d '' -t targets < "$paths"
  git ls-files -z -- "${targets[@]}" > "$files"
  while IFS= read -r -d '' file; do
    name="${file##*/}"
    case "$name" in
      Dockerfile | Dockerfile.* | Containerfile | *.dockerfile) packs[dockerfile]=1 ;;
      *.sh | *.bash) packs[bash]=1 ;;
      *.c | *.h) packs[c]=1 ;;
      *.cs | *.cshtml) packs[csharp]=1 ;;
      *.go) packs[go]=1 ;;
      *.html | *.htm) packs[html]=1 ;;
      *.java | *.jsp) packs[java]=1 ;;
      *.js | *.jsx | *.mjs | *.cjs) packs[javascript]=1 ;;
      *.json) packs[json]=1 ;;
      *.kt | *.kts) packs[kotlin]=1 ;;
      *.php) packs[php]=1 ;;
      *.py) packs[python]=1 ;;
      *.rb | *.erb) packs[ruby]=1 ;;
      *.rs) packs[rust]=1 ;;
      *.scala | *.sbt) packs[scala]=1 ;;
      *.swift) packs[swift]=1 ;;
      *.tf | *.tfvars | *.hcl) packs[terraform]=1 ;;
      *.ts | *.tsx | *.mts | *.cts) packs[typescript]=1 ;;
    esac
  done < "$files"
fi

printf '%s\n' "${!packs[@]}" | sort > "$runner_temp/scan-code.packs"

# ── heading ─────────────────────────────────────────────────────────────────
# The 8bit industries box, the inputs under it, and a blank line.
n=$(wc -l < "$runner_temp/scan-code.packs")
if [ "$n" -eq 1 ]; then scanning="${scanning} · 1 rule pack"; else scanning="${scanning} · ${n} rule packs"; fi
if [ "${#requested[@]}" -gt 0 ]; then how=given; else how=detected; fi
languages="$(paste -sd ' ' "$runner_temp/scan-code.packs") (${how})"
box "8bit industries" "CODE SCANNER" "opengrep ${opengrep_version} · ${scanning}"
inputs paths "$(tr '\0' '\n' < "$paths")" languages "$languages"
echo # a blank line closes the heading

# ── outputs ─────────────────────────────────────────────────────────────────
# For the later steps: the release to install, and for the report the
# tool and when the scan started.
echo "version=${opengrep_version}" >> "$github_output"
echo "sha256=${opengrep_sha256}" >> "$github_output"
echo "tool=opengrep ${opengrep_version}" >> "$github_output"
echo "started-at=$(date +%s)" >> "$github_output"
