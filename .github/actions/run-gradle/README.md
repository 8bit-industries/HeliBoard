# 🏃 run-gradle

Runs one task of the project through its Gradle wrapper, so the Gradle
version is always the project's own.

> ⚠️ Needs a checkout and [setup-gradle](../setup-gradle/README.md) first,
> which installs the JDK.

> ⚠️ Fails when the project has no executable `gradlew`.

```yaml
- uses: 8bit-industries/actions/.github/actions/run-gradle@main
  with:
    # Required. The Gradle task.
    task: assembleRelease
    # Optional. Extra arguments, separated by spaces. Default: none.
    arguments: -Pkey=value
    # Optional. The directory that holds gradlew. Default: the checkout.
    directory: .
```

No configuration file.
