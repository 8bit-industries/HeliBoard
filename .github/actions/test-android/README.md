# 🤖 test-android

Proves an Android app works, or any [Gradle](https://gradle.org/) project.
It installs a JDK and the project's own Gradle wrapper with
[setup-gradle](../setup-gradle/README.md), runs the task that runs the unit tests, and
reports every failing test as a finding in its test class, with the same
result box and summary as the scans and lints.

The failures come from the JUnit XML results Gradle writes under each
module's `build/test-results`. A finding sits at the line of the test class
the failure's stack trace names; when the class's source can't be found, it
carries no location.

> ℹ️ When a test fails, Gradle's HTML test reports are kept as the run's
> `test-reports` artifact.

> ⚠️ Fails when no task is given.

> ⚠️ Fails when the project has no executable `gradlew`.

```yaml
test:
  name: 🧪 test / 🤖 android
  needs: [detect-changes]
  if: needs.detect-changes.outputs.detected == 'true'
  runs-on: ubuntu-latest
  # A test that hangs would otherwise hold the runner for six hours.
  timeout-minutes: 30
  steps:
    - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
      with:
        persist-credentials: false
    - uses: 8bit-industries/actions/.github/actions/test-android@main
      with:
        # Required. The Gradle task that runs the tests.
        task: testDebugUnitTest
        # Optional. Extra arguments, separated by spaces. Default: none.
        arguments: -Pkey=value
        # Optional. The JDK major version. Default: 17.
        java-version: "17"
        # Optional. The directory that holds gradlew. Default: the checkout.
        directory: .
```

No configuration file.
