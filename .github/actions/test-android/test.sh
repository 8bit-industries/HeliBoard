#!/usr/bin/env bash
# test-android: the 'Test Android' step of action.yml.
#
# Runs the task through the project's own wrapper, from the project's
# directory (the step's working-directory), so the Gradle version is the
# project's. Then turns every failing test in Gradle's JUnit XML results
# into a SARIF result, for the Report step.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
runner_temp=${RUNNER_TEMP:?}         # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to
task=${TASK:?}                       # the Gradle task, e.g. testDebugUnitTest
arguments=${ARGUMENTS-}              # extra arguments, space-separated; may be empty
directory=${DIRECTORY:-.}            # this directory, relative to the checkout, for the SARIF's paths
tool=${TOOL:-gradle}                 # for the line above Gradle's output; its name when unset

# ── helpers ─────────────────────────────────────────────────────────────────
# tool_start and tool_end, the lines around the tool's own output.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── reports ─────────────────────────────────────────────────────────────────
# Where the SARIF goes, set as the step's output before Gradle runs, so the
# Report step finds it on a failure too.
reports="$runner_temp/$(basename "$action_path").reports"
mkdir -p "$reports"
echo "reports=${reports}" >> "$github_output"

# ── test ────────────────────────────────────────────────────────────────────
# The extra arguments split on whitespace, each handed to Gradle as a word
# of its own and never read by a shell. An empty stdin: nothing waits on a
# terminal. Gradle's exit code is the step's.
read -r -a words <<< "$arguments"
status=0
tool_start "$tool"
./gradlew "$task" "${words[@]}" < /dev/null || status=$?
tool_end

# ── results ─────────────────────────────────────────────────────────────────
# Gradle writes one JUnit XML file per test class, under
# <module>/build/test-results/<task>/. None after a passing run means the
# task ran no test: worth a warning, as the check would pass on nothing.
mapfile -d '' -t results < <(find . -path '*/build/test-results/*' -name '*.xml' -type f -print0 | sort -z)
echo "Test result files: ${#results[@]}"
if [ "${#results[@]}" -eq 0 ] && [ "$status" -eq 0 ]; then
  echo "::warning::${task} wrote no test results under ${directory}: did it run any test?"
fi

# ── failures ────────────────────────────────────────────────────────────────
# One line per <testcase> with a <failure> or <error> child: its class, its
# name, the failure's message (its type when it has none) with the XML
# entities resolved, the module the results file is in, and the file and
# line of the first stack frame in the test's own class, if any. Gradle puts
# <testcase ...> and <failure message="..." ...> on lines of their own, and
# the stack trace on the lines after. Fields are separated by \037, which
# no field holds.
failures() {
  awk '
    function attr(line, key,   re) {
      re = " " key "=\"[^\"]*\""
      if (!match(line, re)) return ""
      return substr(line, RSTART + length(key) + 3, RLENGTH - length(key) - 4)
    }
    function unescape(s) {
      gsub(/&#(9|10|13);|\t/, " ", s)
      gsub(/&quot;/, "\"", s); gsub(/&apos;/, "\047", s)
      gsub(/&lt;/, "<", s); gsub(/&gt;/, ">", s)
      gsub(/&amp;/, "\\&", s)
      return s
    }
    function flush() {
      if (failed) printf "%s\037%s\037%s\037%s\037%s\037%s\n", class, name, message, module, file, line
      failed = 0; failing = 0
    }
    FNR == 1 { flush(); module = FILENAME; sub(/\/build\/test-results\/.*$/, "", module) }
    /<testcase[ >]/ {
      flush()
      class = unescape(attr($0, "classname")); name = unescape(attr($0, "name"))
      file = ""; line = ""
      next
    }
    /<(failure|error)[ >\/]/ && !failed {
      failed = 1; failing = 1
      message = attr($0, "message")
      if (message == "") message = attr($0, "type")
      message = unescape(message)
    }
    # A frame of the class: `at <class>.<method>(<file>:<line>)`, the class
    # after a space, or after the class loader and module the JDK may put
    # in front of it (`at app//com.example.Test.adds(Test.kt:12)`).
    function in_class(line,   at) {
      at = index(line, class ".")
      return at > 1 && substr(line, at - 1, 1) ~ /[ \/]/ && line ~ /^[[:space:]]*at /
    }
    failing && file == "" && in_class($0) && match($0, /\([^:()]+:[0-9]+\)/) {
      where = substr($0, RSTART + 1, RLENGTH - 2)
      file = where; sub(/:[0-9]+$/, "", file)
      line = where; sub(/^.*:/, "", line)
    }
    /<\/(failure|error)>|<(failure|error)[^>]*\/>/ { failing = 0 }
    /<\/testcase>/ { flush() }
    END { flush() }
  ' "$@"
}

# source_of <module> <class> <file>: the test's source file, relative to the
# checkout, when exactly one file of its package under the module's
# src/*/java or src/*/kotlin has that name (the frame's file, or the class's
# own name as .kt or .java when no frame names one); nothing otherwise, so a
# result is never placed in the wrong file.
source_of() {
  local module=$1 class=${2%%\$*} file=$3 package found=()
  package=${class%.*}
  if [ "$package" = "$class" ]; then package=""; fi
  package=${package//./\/}
  local names=("$file") name
  if [ -z "$file" ]; then names=("${class##*.}.kt" "${class##*.}.java"); fi
  shopt -s nullglob
  for name in "${names[@]}"; do
    found+=("$module"/src/*/java/"${package:+$package/}$name" "$module"/src/*/kotlin/"${package:+$package/}$name")
  done
  shopt -u nullglob
  if [ "${#found[@]}" -ne 1 ]; then return 0; fi
  file=${found[0]#./}
  if [ "$directory" != . ]; then file="${directory%/}/$file"; fi
  printf '%s' "$file"
}

# ── SARIF ───────────────────────────────────────────────────────────────────
# Each failure an error, its rule `failing-test`, its message the test and
# what failed. At its source file when that is found, and at the frame's
# line when that is in the same file; with no file, no location.
{
  if [ "${#results[@]}" -gt 0 ]; then
    while IFS=$'\037' read -r class name message module file line; do
      where=$(source_of "$module" "$class" "$file")
      if [ -z "$where" ] || [ -z "$file" ]; then line=0; fi
      printf '%s\037%s\037%s\n' "${class}.${name}${message:+: $message}" "$where" "${line:-0}"
    done < <(failures "${results[@]}")
  fi
} | jq -R -s '{
  version: "2.1.0",
  "$schema": "https://json.schemastore.org/sarif-2.1.0.json",
  runs: [{
    tool: { driver: { name: "gradle", informationUri: "https://gradle.org/", rules: [] } },
    results: [split("\n")[] | select(length > 0) | split("\u001f") | {
      ruleId: "failing-test",
      level: "error",
      message: { text: .[0] },
      locations: (if .[1] == "" then [] else [{ physicalLocation: (
        { artifactLocation: { uri: .[1] } }
        + (if .[2] == "0" then {} else { region: { startLine: (.[2] | tonumber) } } end)
      ) }] end)
    }]
  }]
}' > "$reports/tests.sarif"
exit "$status"
