#!/usr/bin/env bash
# test-shell: the 'Test shell scripts' step of action.yml.
#
# Runs bats over the tests Prepare found, from the root of the checkout,
# with an empty stdin, the test files side by side and the tests of one file
# in order, and turns every failing test into a SARIF result at the line
# bats names, for the Report step.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
runner_temp=${RUNNER_TEMP:?}         # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to
# Where install.sh put bats and parallel. Unset on a runner;
# .github/scripts/run-action.sh passes a directory that outlives the run.
install_dir=${INSTALL_DIR:-$runner_temp/$(basename "$action_path").install}
tool=${TOOL:-bats}  # tool and version, for the line above its output; its name when unset

# ── helpers ─────────────────────────────────────────────────────────────────
# tool_start and tool_end, the lines around the tool's own output.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── tests and reports ───────────────────────────────────────────────────────
# The tests Prepare wrote, and where the SARIF goes, set as the step's
# output before bats runs, so the Report step finds it on a failure too.
mapfile -d '' -t tests < "$runner_temp/$(basename "$action_path").files"
reports="$runner_temp/$(basename "$action_path").reports"
mkdir -p "$reports"
echo "reports=${reports}" >> "$github_output"
echo "Test files: ${#tests[@]}"
# None, which Prepare lets through only when told to: nothing to test.
if [ "${#tests[@]}" -eq 0 ]; then exit 0; fi

# ── parallel ────────────────────────────────────────────────────────────────
# bats runs the files side by side through GNU parallel, which it looks up
# on the PATH, one job per processor, and the tests of one file in order,
# as a file's tests may build on its setup_file. It refuses that below two
# jobs, so a single processor runs two. --will-cite drops the notice parallel
# prints until it is cited, and its own files go to the scratch directory
# rather than ~/.parallel. Its output comes file by file, in order, so the
# TAP reads as it would one file after another.
PARALLEL_HOME="$runner_temp/$(basename "$action_path").parallel"
export PARALLEL=--will-cite PARALLEL_HOME
PATH="$install_dir/bin:$PATH"
jobs=$(nproc)
if [ "$jobs" -lt 2 ]; then jobs=2; fi

# ── test ────────────────────────────────────────────────────────────────────
# TAP, shown and kept for the SARIF. An empty stdin: a test that reads input
# none sends then fails at once, instead of waiting on a terminal. Without
# what this step was handed for itself (where bats is, the machine's
# switches, its own GITHUB_OUTPUT): the scripts under test see none of it,
# on a runner or on a machine.
status=0
tool_start "$tool"
env -u INSTALL_DIR -u STAGED -u EMPTY_OK -u FIX -u TOOL -u GITHUB_OUTPUT \
  "$install_dir/bin/bats" --jobs "$jobs" --no-parallelize-within-files \
  --formatter tap --print-output-on-failure "${tests[@]}" < /dev/null \
  | tee "$reports/tests.tap" || status=$?
tool_end

# ── SARIF ───────────────────────────────────────────────────────────────────
# One result per `not ok` line, an error, its rule the failing test, at the
# file and line of the first `in test file <file>, line <n>` under it; with
# no such line, the result has no location.
awk '
  function flush() { if (name != "") printf "%s\t%s\t%s\n", name, file, line; name = "" }
  /^not ok [0-9]+ / { flush(); name = $0; sub(/^not ok [0-9]+ /, "", name); file = ""; line = 0; next }
  /^ok [0-9]+ / { flush(); next }
  name != "" && file == "" && match($0, /in test file [^,]+, line [0-9]+/) {
    where = substr($0, RSTART + 13, RLENGTH - 13)
    file = where; sub(/, line [0-9]+$/, "", file)
    line = where; sub(/^.*, line /, "", line)
  }
  END { flush() }
' "$reports/tests.tap" | jq -R -s '{
  version: "2.1.0",
  "$schema": "https://json.schemastore.org/sarif-2.1.0.json",
  runs: [{
    tool: { driver: { name: "bats", informationUri: "https://github.com/bats-core/bats-core", rules: [] } },
    results: [split("\n")[] | select(length > 0) | split("\t") | {
      ruleId: "failing-test",
      level: "error",
      message: { text: .[0] },
      locations: (if .[1] == "" then [] else [{ physicalLocation: {
        artifactLocation: { uri: .[1] },
        region: { startLine: (.[2] | tonumber) }
      } }] end)
    }]
  }]
}' > "$reports/tests.sarif"
exit "$status"
