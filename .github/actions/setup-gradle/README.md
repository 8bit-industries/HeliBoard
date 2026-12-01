# 🐘 setup-gradle

Prepares a Gradle build: installs a JDK and the project's own Gradle
wrapper, verified against its checksum, with dependencies and build output
cached between runs.

> 🔒 The cache is written from the default branch only, so a pull request
> can't plant anything in the cache that a release build reads.

```yaml
- uses: 8bit-industries/actions/.github/actions/setup-gradle@main
  with:
    # Optional. The JDK major version. Default: 17.
    java-version: "17"
    # Optional. The JDK distribution. Default: temurin.
    java-distribution: temurin
```

No configuration file.
