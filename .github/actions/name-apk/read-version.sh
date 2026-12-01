#!/usr/bin/env bash
# name-apk: the 'Read version' step of action.yml.
#
# Reads versionName and versionCode from the APK with aapt2, fails when an
# expected versionName is given and differs, and writes both as the step's
# outputs `name` and `code`. The APK's name, version and checksum go into a
# markdown file, output as `summary-file`, which the calling action's Report
# step appends to the job summary: this step writes none itself.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
apk_directory=${APK_DIRECTORY:?}            # the directory holding the APK
signed=${SIGNED:?}                          # 'true' or 'false'
expected=${EXPECTED_VERSION_NAME-}          # versionName wanted; may be empty
android_home=${ANDROID_HOME:?}              # the Android SDK, the runner's
runner_temp=${RUNNER_TEMP:?}                # the runner's scratch directory
github_output=${GITHUB_OUTPUT:?}            # the step's outputs

# ── aapt2 ───────────────────────────────────────────────────────────────────
# From the newest build-tools. sed, not head, picks a line here and below:
# head exits early, and under pipefail the SIGPIPE that gives the writer
# fails the step.
build_tools=$({ find "$android_home/build-tools" -mindepth 1 -maxdepth 1 -type d 2> /dev/null || true; } | sort -V | sed -n '$p')
if [ -z "$build_tools" ]; then
  echo "::error::No Android build-tools under ${android_home}/build-tools."
  exit 1
fi

# ── version ─────────────────────────────────────────────────────────────────
apk=$(find "$apk_directory" -maxdepth 1 -name '*.apk' | sort | sed -n '1p')
if [ -z "$apk" ]; then
  echo "::error::No APK found in ${apk_directory}."
  exit 1
fi
badging=$("$build_tools/aapt2" dump badging "$apk" | sed -n '/^package:/p')
name=$(printf '%s' "$badging" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
code=$(printf '%s' "$badging" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p")
if [ -z "$name" ] || [ -z "$code" ]; then
  echo "::error::Could not read the version from ${apk}."
  exit 1
fi
if [ -n "$expected" ] && [ "$name" != "$expected" ]; then
  echo "::error::The APK's versionName is '${name}', but this run was versioned for '${expected}'."
  exit 1
fi

# ── summary ─────────────────────────────────────────────────────────────────
# For the job summary: the APK, its version, whether it is signed, and its
# checksum.
summary="$runner_temp/name-apk-summary.md"
{
  echo "#### 🤖 $(basename "$apk")"
  echo
  echo "Version \`${name}\` (code \`${code}\`), signed: \`${signed}\`"
  echo
  echo '```'
  (cd "$apk_directory" && sha256sum -- "$(basename "$apk")")
  echo '```'
} > "$summary"

# ── outputs ─────────────────────────────────────────────────────────────────
{
  echo "name=${name}"
  echo "code=${code}"
  echo "summary-file=${summary}"
} >> "$github_output"
