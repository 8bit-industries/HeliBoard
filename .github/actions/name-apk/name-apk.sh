#!/usr/bin/env bash
# name-apk: the 'Name' step of action.yml.
#
# Renames the one APK in the directory to <apk-name>.apk, or
# <apk-name>-unsigned.apk when it is not signed, and writes that name
# without `.apk` as the step's output `name`.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
apk_directory=${APK_DIRECTORY:?}  # the directory holding the APK
apk_name=${APK_NAME?}             # the name wanted, without .apk
signed=${SIGNED:?}                # 'true' or 'false'
github_output=${GITHUB_OUTPUT:?}  # file the step's outputs are appended to

# ── name ────────────────────────────────────────────────────────────────────
if ! [[ "$apk_name" =~ ^[0-9A-Za-z][0-9A-Za-z._-]*$ ]]; then
  echo "::error::apk-name '${apk_name}' is not usable as a file name."
  exit 1
fi
name=$apk_name
if [ "$signed" != true ]; then name="${name}-unsigned"; fi

# ── rename ──────────────────────────────────────────────────────────────────
shopt -s nullglob
apks=("$apk_directory"/*.apk)
if [ "${#apks[@]}" -ne 1 ]; then
  echo "::error::Expected one APK in ${apk_directory}, found ${#apks[@]}."
  exit 1
fi
if [ "${apks[0]}" != "${apk_directory}/${name}.apk" ]; then
  mv -- "${apks[0]}" "${apk_directory}/${name}.apk"
fi
echo "name=${name}" >> "$github_output"
