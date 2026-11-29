#!/usr/bin/env bash
# sign-apk: the 'Sign' step of action.yml.
#
# Aligns and signs every APK in the directory with the newest build-tools
# under ANDROID_HOME, in place. The keystore is decoded into a directory of
# its own that is removed on exit, and both passwords reach apksigner through
# the environment, never on its command line.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables. An empty secret is
# how a missing one arrives: GitHub does not fail the job, it substitutes an
# empty string. So each is checked below with its name, not here.
apk_directory=${APK_DIRECTORY:?}         # the directory holding the APKs
android_home=${ANDROID_HOME:?}           # the Android SDK, the runner's
keystore_base64=${KEYSTORE_BASE64-}      # the keystore, base64-encoded
key_alias=${KEY_ALIAS-}                  # the key's alias in the keystore
# KEYSTORE_PASSWORD and KEY_PASSWORD stay in the environment, where
# apksigner reads them (`env:` below); only their presence is checked.

# ── secrets ─────────────────────────────────────────────────────────────────
for name in KEYSTORE_BASE64 KEYSTORE_PASSWORD KEY_ALIAS KEY_PASSWORD; do
  if [ -z "${!name-}" ]; then
    echo "::error::Signing was requested but ${name} is empty. Set the signing secrets on the repository."
    exit 1
  fi
done

# ── build-tools ─────────────────────────────────────────────────────────────
# The newest version installed. sed, not head, takes the last line: head
# exits early, and under pipefail the SIGPIPE that gives the writer fails.
build_tools=$({ find "$android_home/build-tools" -mindepth 1 -maxdepth 1 -type d 2> /dev/null || true; } | sort -V | sed -n '$p')
if [ -z "$build_tools" ]; then
  echo "::error::No Android build-tools under ${android_home}/build-tools."
  exit 1
fi

# ── APKs ────────────────────────────────────────────────────────────────────
shopt -s nullglob
apks=("$apk_directory"/*.apk)
if [ "${#apks[@]}" -eq 0 ]; then
  echo "::error::No APK found in ${apk_directory}."
  exit 1
fi

# ── keystore ────────────────────────────────────────────────────────────────
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
printf '%s' "$keystore_base64" | base64 -d > "$work/keystore"

# ── sign ────────────────────────────────────────────────────────────────────
for apk in "${apks[@]}"; do
  aligned="$work/$(basename "$apk")"
  # Align BEFORE signing: apksigner's v2+ signatures cover the whole file,
  # so aligning afterwards would invalidate them.
  "$build_tools/zipalign" -f -p 4 "$apk" "$aligned"
  "$build_tools/apksigner" sign \
    --ks "$work/keystore" \
    --ks-pass env:KEYSTORE_PASSWORD \
    --ks-key-alias "$key_alias" \
    --key-pass env:KEY_PASSWORD \
    --out "$apk" \
    "$aligned"
  rm -f "$apk.idsig"

  # The certificate digest is identity, not a credential: it is what tells
  # two builds signed with the same key apart from an impostor.
  echo "Signed $(basename "$apk"):"
  "$build_tools/apksigner" verify --print-certs "$apk" | grep 'SHA-256'
done
