#!/usr/bin/env bash
# job.version.yaml: the 'Version' step.
#
# Decides the version of this run from the build file's versionName, the
# branch and the commits on top of upstream's nearest release tag, and
# whether the run is released. job.version.yaml says what each part means.
set -euo pipefail

# ── parameters ──────────────────────────────────────────────────────────────
# Everything this script reads from the environment: what job.version.yaml
# passes in through env:, and the runner's own variables. GH_TOKEN and
# GH_REPO are read by gh itself.
build_file=${BUILD_FILE:?}             # the Gradle file that sets versionName
head_branch=${HEAD_BRANCH-}            # a pull request's branch; else empty
ref_name=${REF_NAME:?}                 # github.ref_name
ref_type=${REF_TYPE:?}                 # github.ref_type: branch or tag
event_name=${GITHUB_EVENT_NAME:?}      # github.event_name
github_output=${GITHUB_OUTPUT:?}       # the step's outputs
step_summary=${GITHUB_STEP_SUMMARY:?}  # the job summary

if [ "$event_name" = "pull_request" ]; then
  branch="$head_branch"
elif [ "$ref_type" = "branch" ]; then
  branch="$ref_name"
else
  echo "::error::A run is versioned from a branch, not from the ${ref_type} '${ref_name}'."
  exit 1
fi

# sed, not head, picks the first match: head exits early, and
# under pipefail the SIGPIPE that gives the writer fails the step.
upstream=$(sed -n 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' "$build_file" | sed -n '1p')
if ! [[ "$upstream" =~ ^[0-9A-Za-z][0-9A-Za-z._-]*$ ]]; then
  echo "::error::Could not read a usable versionName from ${build_file} (got '${upstream}')."
  exit 1
fi

# Upstream's nearest release tag below this commit. Ours all carry
# `-8bit`, so they are never mistaken for it.
if ! base=$(git describe --tags --abbrev=0 --match 'v[0-9]*' --exclude '*-8bit*' HEAD 2>/dev/null); then
  echo "::error::No upstream release tag is an ancestor of this commit, so there is nothing to count from."
  exit 1
fi
counter=$(git rev-list --count "${base}..HEAD")

# Tag-safe form of the branch's last path segment: lower case,
# anything else than a letter or digit becomes one hyphen, at
# most 40 long.
slug=$(printf '%s' "${branch##*/}" | tr '[:upper:]' '[:lower:]' \
  | sed -E 's/[^a-z0-9]+/-/g; s/^-+//; s/-+$//' | cut -c1-40 | sed -E 's/-+$//')
if [ -z "$slug" ]; then
  echo "::error::Cannot make a version out of the branch name '${branch}'."
  exit 1
fi

version="${upstream}-8bit-${slug}.${counter}"
tag="v${version}"
title="8bit keyboard ${upstream} (${slug} ${counter})"
apk_name="8bit-keyboard-${upstream}-${slug}.${counter}"

# Only `beta` is released, and a commit only once. A tag that
# already exists is either this commit, released before, or
# another commit that counted to the same number, which a branch
# without force pushes never produces.
publish=false
if [ "$event_name" != "pull_request" ] && [ "$branch" = "beta" ]; then
  publish=true
  head=$(git rev-parse HEAD)
  if tagged=$(git rev-parse -q --verify "refs/tags/${tag}^{commit}"); then
    if [ "$tagged" != "$head" ]; then
      echo "::error::${tag} already exists at ${tagged::8}, but this is ${head::8}."
      exit 1
    fi
    # A tag without a release is a run that failed half-way: publish.
    if gh release view "$tag" > /dev/null 2>&1; then
      publish=false
      echo "::notice::${tag} is already released for this commit. Nothing will be published."
    fi
  fi
fi

{
  echo "version=${version}"
  echo "upstream-version=${upstream}"
  echo "tag=${tag}"
  echo "title=${title}"
  echo "apk-name=${apk_name}"
  echo "publish=${publish}"
} >> "$github_output"
# The run's name cannot carry the version, so the run's page does:
# as an annotation at its top and as the headline of the summary.
echo "::notice title=8bit keyboard v${version}::${counter} commits on top of ${base}, branch ${branch}, release: ${publish}"
{
  echo "# 8bit keyboard v${version}"
  echo "${counter} commits on top of \`${base}\`, branch \`${branch}\`, release: \`${publish}\`"
} >> "$step_summary"
