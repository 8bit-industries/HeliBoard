#!/usr/bin/env bash
# build-android: the 'Prepare' step of action.yml.
#
# First, so the heading is the first thing in the log: it draws it, under
# it the inputs the build was called with. Of each keystore input it is told
# only whether it was given, and names it the caller's secret, never shows
# it. A signed build without all four stops here, before the JDK and Gradle
# are fetched. Outputs the tool and when the build started, for the report.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}                  # this action's directory
github_output=${GITHUB_OUTPUT:?}                     # file the step's outputs are appended to
task=${TASK?}                                        # input `task`
apk_directory=${APK_DIRECTORY?}                      # input `apk-directory`
sign=${SIGN?}                                        # input `sign`: 'true' or 'false'
apk_name=${APK_NAME?}                                # input `apk-name`
version_name=${VERSION_NAME?}                        # input `version-name`
expected_version_name=${EXPECTED_VERSION_NAME?}      # input `expected-version-name`
java_version=${JAVA_VERSION?}                        # input `java-version`
keystore_base64_given=${KEYSTORE_BASE64_GIVEN:?}     # input `keystore-base64`, never its value: 'true' when given
keystore_password_given=${KEYSTORE_PASSWORD_GIVEN:?} # input `keystore-password`, never its value: 'true' when given
key_alias_given=${KEY_ALIAS_GIVEN:?}                 # input `key-alias`, never its value: 'true' when given
key_password_given=${KEY_PASSWORD_GIVEN:?}           # input `key-password`, never its value: 'true' when given

# ── defaults ────────────────────────────────────────────────────────────────
# The same as each input's `default:` in action.yml, which build-android.bats
# holds them to. A value equal to it is marked in the heading.
default_task=assembleRelease
default_apk_directory=app/build/outputs/apk/release
default_sign=true
default_version_name=""
default_expected_version_name=""
default_java_version=17

# ── helpers ─────────────────────────────────────────────────────────────────
# box and inputs, which draw the heading.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# shown <value> <default>: the value, `none` when empty, marked `(default)`
# when it is the default.
shown() {
  if [ "$1" = "$2" ]; then mark "${1:-none}" "(default)"; else printf '%s' "${1:-none}"; fi
}

# secret <given>: whose a keystore input is, never what it holds.
secret() {
  if [ "$1" = true ]; then printf "the caller's secret"; else printf none; fi
}

# ── outputs ─────────────────────────────────────────────────────────────────
# For the report: the tool and when the build started. First, so a build
# stopped below still reports how long it took and with what.
tool="gradle wrapper"
{
  echo "tool=${tool}"
  echo "started-at=$(date +%s)"
} >> "$github_output"

# ── signing ─────────────────────────────────────────────────────────────────
# Empty is how a missing secret arrives. Checked here, before the build,
# rather than by the signing step after it.
if [ "$sign" = true ]; then
  missing=()
  if [ "$keystore_base64_given" != true ]; then missing+=(keystore-base64); fi
  if [ "$keystore_password_given" != true ]; then missing+=(keystore-password); fi
  if [ "$key_alias_given" != true ]; then missing+=(key-alias); fi
  if [ "$key_password_given" != true ]; then missing+=(key-password); fi
  if [ "${#missing[@]}" -gt 0 ]; then
    echo "::error::sign is on, but ${missing[*]} is empty: is the secret that holds it missing?"
    exit 1
  fi
  signing=signed
else
  signing=unsigned
fi

# ── heading ─────────────────────────────────────────────────────────────────
# The 8bit industries box, the inputs under it, and a blank line.
box "8bit industries" "🤖 ANDROID BUILDER" "${tool} · task ${task} · ${signing}"
inputs task "$(shown "$task" "$default_task")" \
  apk-directory "$(shown "$apk_directory" "$default_apk_directory")" \
  sign "$(shown "$sign" "$default_sign")" \
  apk-name "$apk_name" \
  version-name "$(shown "$version_name" "$default_version_name")" \
  expected-version-name "$(shown "$expected_version_name" "$default_expected_version_name")" \
  java-version "$(shown "$java_version" "$default_java_version")" \
  keystore-base64 "$(secret "$keystore_base64_given")" \
  keystore-password "$(secret "$keystore_password_given")" \
  key-alias "$(secret "$key_alias_given")" \
  key-password "$(secret "$key_password_given")"
echo # a blank line closes the heading
