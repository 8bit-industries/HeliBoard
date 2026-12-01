# 🐙 release-github

Publishes every file in a directory as a new GitHub Release at the commit
of the run. Its notes list the pull requests merged since the previous
release, the run that built it and each file's checksum. Given the name of
an artifact of the run, it first downloads that artifact's files into the
directory. [job.release.yaml](../../workflows/README.md#-jobreleaseyaml) wraps it as a
job, which is the simpler way to use it.

> ⚠️ Fails when the tag already exists or GitHub cannot say whether it does,
> when the artifact does not exist, and when the directory holds no file.

```yaml
- uses: 8bit-industries/actions/.github/actions/release-github@main
  with:
    # Optional. An artifact of the run whose files to download into the
    # directory and release. Default: none, the directory's files as they
    # are.
    artifact-name: apk
    # Required. The directory whose files become the release assets.
    directory: dist
    # Required. The tag to create.
    tag: v1.2.0
    # Optional. The release title. Default: the tag.
    title: ""
    # Optional. Marks the release as a prerelease. Default: false.
    prerelease: "false"
    # Optional. A token allowed contents: write. Default: the run's own.
    token: ${{ github.token }}
```

No configuration file.
