#!/usr/bin/env bash
# name-apk: the 'Read version' step of action.yml.
#
# Reads versionName and versionCode from the APK with aapt2, fails when an
# expected versionName is given and differs, and writes both as the step's
# outputs `name` and `code`, with the APK's checksum in the job summary.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
apk_directory=${APK_DIRECTORY:?}            # the directory holding the APK
signed=${SIGNED:?}                          # 'true' or 'false'
expected=${EXPECTED_VERSION_NAME-}          # versionName wanted; may be empty
android_home=${ANDROID_HOME:?}              # the Android SDK, the runner's
github_output=${GITHUB_OUTPUT:?}            # the step's outputs
step_summary=${GITHUB_STEP_SUMMARY:?}       # the job summary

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

# ── outputs ─────────────────────────────────────────────────────────────────
echo "name=${name}" >> "$github_output"
echo "code=${code}" >> "$github_output"
{
  echo "## 🤖 $(basename "$apk")"
  echo "Version \`${name}\` (code \`${code}\`), signed: \`${signed}\`"
  echo '```'
  (cd "$apk_directory" && sha256sum -- "$(basename "$apk")")
  echo '```'
} >> "$step_summary"
