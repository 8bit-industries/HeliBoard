#!/usr/bin/env bash
# scan-images: the 'Prepare' step of action.yml.
#
# First, so the heading is the first thing in the log: it draws it, under
# it the inputs the scan was called with.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables.
action_path=${GITHUB_ACTION_PATH:?}  # this action's directory
github_output=${GITHUB_OUTPUT:?}     # file the step's outputs are appended to
image_artifact=${IMAGE_ARTIFACT?}    # input `image-artifact`
grype_version=${GRYPE_VERSION:?}     # pinned grype release
grype_sha256=${GRYPE_SHA256:?}       # sha256 of its release asset

# ── helpers ─────────────────────────────────────────────────────────────────
# box and inputs, which draw the heading.
export LC_ALL=C.UTF-8 # ${#…} counts characters, not bytes
# shellcheck source=../../scripts/box.sh
. "$action_path/../../scripts/box.sh"

# ── heading ─────────────────────────────────────────────────────────────────
# The 8bit industries box, the inputs under it, and a blank line.
box "8bit industries" "IMAGE SCANNER" "grype ${grype_version} · image ${image_artifact}"
inputs image-artifact "$image_artifact"
echo # a blank line closes the heading

# ── outputs ─────────────────────────────────────────────────────────────────
# For the later steps: the release to install, and for the report the
# tool and when the scan started.
echo "version=${grype_version}" >> "$github_output"
echo "sha256=${grype_sha256}" >> "$github_output"
echo "tool=grype ${grype_version}" >> "$github_output"
echo "started-at=$(date +%s)" >> "$github_output"
