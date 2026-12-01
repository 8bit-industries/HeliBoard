# 📛 name-apk

Gives the APK the name of the run and confirms its version from the APK
itself, as Android will read it, not from a build file. An unsigned APK
gets `-unsigned` in its name, so it is never mistaken for one that
installs. It writes the APK's name, version and checksum as markdown to a
file, output as `summary-file`, for the calling job to add to the run's
summary page; [build-android](../build-android/README.md) does.

> ⚠️ Fails when `apk-name` is not a usable file name: it starts with a
> letter or digit and holds only letters, digits, `.`, `_` and `-`.

> ⚠️ Fails when the directory doesn't hold exactly one APK.

> ⚠️ Fails when an expected version is given and the APK carries another.

```yaml
- uses: 8bit-industries/actions/.github/actions/name-apk@main
  id: apk
  with:
    # Required. The directory that holds the APK.
    apk-directory: app/build/outputs/apk/release
    # Required. The name, without .apk.
    apk-name: your-app-1.2.0
    # Required. Whether the APK is signed: "true" or "false".
    signed: "true"
    # Optional. The versionName the APK must carry. Default: not checked.
    expected-version-name: 1.2.0
# Outputs: steps.apk.outputs.name, version-name, version-code and
# summary-file.
```

No configuration file.
