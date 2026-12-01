# 🤖 build-android

Builds one variant of an Android app, signs it unless told not to, names it
and uploads the APK as an artifact of the run, through four actions:
[setup-gradle](../setup-gradle/README.md),
[run-gradle](../run-gradle/README.md), [sign-apk](../sign-apk/README.md)
and [name-apk](../name-apk/README.md). An unsigned build gets `-unsigned`
appended to its name. When any step fails, it uploads Gradle's reports
instead, as the artifact `build-reports`.

When it is done, whether the build succeeded or not, a result box in the
log and the run's summary page show the APK's name, whether it is signed
and its version, with a link to the APK's artifact. The summary page also
carries the APK's checksum.

> ⚠️ Needs a checkout of the Android project first.

> ⚠️ Fails before the build when `sign` is on and a signing input is empty,
> which is how a missing secret arrives.

> ⚠️ Fails after the build when the APK directory doesn't hold exactly one
> APK.

> ⚠️ Fails after the build when `expected-version-name` is given and the
> APK carries another.

> ⚠️ Fails after the build when `apk-name` is not a usable file name: it
> starts with a letter or digit and holds only letters, digits, `.`, `_`
> and `-`.

> ℹ️ Its log names each signing input as the caller's secret, never its
> value.

```yaml
build:
  name: 🔨 build / 🤖 android
  needs: [detect-changes]
  if: needs.detect-changes.outputs.detected == 'true'
  runs-on: ubuntu-latest
  timeout-minutes: 45
  outputs:
    artifact-name: ${{ steps.build.outputs.artifact-name }}
  steps:
    - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
      with:
        persist-credentials: false
    - uses: 8bit-industries/actions/.github/actions/build-android@main
      id: build
      with:
        # Required. The APK's name without .apk, which is also the artifact's.
        apk-name: your-app-1.2.0
        # Optional. The Gradle task. Default: assembleRelease.
        task: assembleRelease
        # Optional. Where the task writes the APK.
        # Default: app/build/outputs/apk/release.
        apk-directory: app/build/outputs/apk/release
        # Optional. Signs the APK: "true" or "false". Default: "true".
        sign: "true"
        # Optional. The versionName to build with, handed to Gradle as the
        # property versionNameOverride. Default: the build file's own.
        version-name: ""
        # Optional. The versionName the APK must carry. Default: not checked.
        expected-version-name: ""
        # Optional. The JDK major version. Default: 17.
        java-version: "17"
        # The keystore, base64-encoded, its password, and the key. Needed only
        # when sign is on.
        keystore-base64: ${{ secrets.ANDROID_KEYSTORE_BASE64 }}
        keystore-password: ${{ secrets.ANDROID_KEYSTORE_PASSWORD }}
        key-alias: ${{ secrets.ANDROID_KEY_ALIAS }}
        key-password: ${{ secrets.ANDROID_KEY_PASSWORD }}
    # Outputs: steps.build.outputs.artifact-name, version-name and
    # version-code.
```

No configuration file.
