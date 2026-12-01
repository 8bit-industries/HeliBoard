#!/usr/bin/env bash
# test-android: the 'Prepare' step of action.yml.
#
# First, so the heading is the first thing in the log: it draws it, under
# it the inputs the tests were called with. It also checks there is a task
# to run and a wrapper to run it with, so a run that cannot test stops here,
# before a JDK is installed.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to
input_task=${TASK?}                  # input `task`: the Gradle task; empty fails
input_arguments=${ARGUMENTS?}        # input `arguments`: extra Gradle arguments, may be empty
input_java_version=${JAVA_VERSION?}  # input `java-version`: empty means the default
input_directory=${DIRECTORY?}        # input `directory`: where gradlew is; empty means the checkout

# ── defaults ────────────────────────────────────────────────────────────────
# What an empty input means: the same as its `default:` in action.yml, which
# prepare.bats holds it to. A value equal to it is marked in the heading.
default_arguments=""
default_java_version=17
default_directory=.

# ── helpers ─────────────────────────────────────────────────────────────────
# box, inputs and info, which draw the heading.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# trim <text>: without leading and trailing whitespace.
trim() {
  local text=$1
  text="${text#"${text%%[![:space:]]*}"}"
  printf '%s' "${text%"${text##*[![:space:]]}"}"
}

# ── inputs ──────────────────────────────────────────────────────────────────
# Trimmed, each empty one at its default; task has none, and an empty one
# fails below. The directory without a trailing slash, so the paths built
# on it read cleanly.
task=$(trim "$input_task")
arguments=$(trim "$input_arguments")
java_version=$(trim "$input_java_version")
directory=$(trim "$input_directory")
if [ -z "$arguments" ]; then arguments=$default_arguments; fi
if [ -z "$java_version" ]; then java_version=$default_java_version; fi
if [ -z "$directory" ]; then directory=$default_directory; fi
while [ "$directory" != / ] && [ "${directory%/}" != "$directory" ]; do directory=${directory%/}; done
wrapper="$directory/gradlew"
if [ "$directory" = . ]; then wrapper=gradlew; fi

# ── heading ─────────────────────────────────────────────────────────────────
# The 8bit industries box, the inputs under it, what the run derives from
# them, and a blank line.
box "8bit industries" "🤖 ANDROID TESTER" "gradle ${task:-(no task)} · ${directory}"
inputs task "$task" \
  arguments "$(mark_default "$arguments" "$default_arguments")" \
  java-version "$(mark_default "$java_version" "$default_java_version")" \
  directory "$(mark_default "$directory" "$default_directory")"
info wrapper "$wrapper" \
  results "${directory}/**/build/test-results"
echo # a blank line closes the heading

# ── outputs ─────────────────────────────────────────────────────────────────
# For the later steps: what to set up and run, and where; for the report
# the tool and when the tests started.
{
  echo "task=${task}"
  echo "java-version=${java_version}"
  echo "directory=${directory}"
  echo "tool=gradle ${task}"
  echo "started-at=$(date +%s)"
} >> "$github_output"

# ── checks ──────────────────────────────────────────────────────────────────
# No task is no test: the tests were asked for, so the call is wrong. Nor
# is a project without its wrapper, which the Test step runs the task with.
if [ -z "$task" ]; then
  echo "::error::no Gradle task: name the task that runs the tests, e.g. testDebugUnitTest"
  exit 1
fi
if [ ! -f "$wrapper" ] || [ ! -x "$wrapper" ]; then
  echo "::error::no executable gradlew in ${directory}"
  exit 1
fi
