#!/usr/bin/env bash
# release-github: the 'Release' step of action.yml.
#
# Creates the release and its tag at the commit of the run, with GitHub's
# own changelog (the pull requests merged since the previous release), the
# run that built it and the assets' checksums as its notes. The first
# release of a repository lists everything up to it.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what action.yml
# passes in through env:, and the runner's own variables. GH_TOKEN is read
# by gh itself.
repository=${GH_REPO:?}               # owner/name, where the release goes
directory=${DIRECTORY:?}              # the assets
tag=${TAG:?}                          # the tag to create
title=${TITLE-}                       # the title; the tag when empty
prerelease=${PRERELEASE:-false}       # 'true' or 'false'
sha=${GITHUB_SHA:?}                   # the commit of the run
run_id=${GITHUB_RUN_ID:?}             # the run, named in the notes
server_url=${GITHUB_SERVER_URL:?}     # https://github.com
runner_temp=${RUNNER_TEMP:?}          # the runner's scratch directory
step_summary=${GITHUB_STEP_SUMMARY:?} # the job summary

# ── assets ──────────────────────────────────────────────────────────────────
shopt -s nullglob
assets=("$directory"/*)
if [ "${#assets[@]}" -eq 0 ]; then
  echo "::error::${directory} holds no files to release."
  exit 1
fi

# ── tag ─────────────────────────────────────────────────────────────────────
# gh would release an existing tag as it is, wherever it points, and ignore
# --target: a tag that exists fails instead. Only GitHub's 404 says it does
# not; any other failure, a rate limit or an outage, leaves it unknown.
if lookup=$(gh api "repos/${repository}/git/ref/tags/${tag}" 2>&1); then
  echo "::error::The tag ${tag} exists already."
  exit 1
elif [[ "$lookup" != *"HTTP 404"* ]]; then
  echo "::error::Could not check whether the tag ${tag} exists: ${lookup}"
  exit 1
fi

# ── notes ───────────────────────────────────────────────────────────────────
notes="$runner_temp/release-notes.md"
{
  gh api "repos/${repository}/releases/generate-notes" \
    -f tag_name="$tag" \
    -f target_commitish="$sha" \
    --jq .body
  echo
  echo "Built from ${sha} by run ${run_id}."
  echo
  echo '```'
  (cd "$directory" && sha256sum -- *)
  echo '```'
} > "$notes"

# ── release ─────────────────────────────────────────────────────────────────
flags=()
if [ "$prerelease" = true ]; then flags+=(--prerelease); fi
gh release create "$tag" "${assets[@]}" \
  --target "$sha" \
  --title "${title:-$tag}" \
  --notes-file "$notes" \
  "${flags[@]}"

echo "Released [${tag}](${server_url}/${repository}/releases/tag/${tag})" >> "$step_summary"
