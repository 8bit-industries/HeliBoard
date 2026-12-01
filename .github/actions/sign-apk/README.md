# 🔏 sign-apk

Signs every APK in a directory with your release key, after the build. Your
build files need no signing configuration, and the keystore never touches
the checkout: it is decoded to a temporary directory and removed. The
passwords never appear on a command line. The log shows each APK's
certificate digest, so a reader can confirm which key signed it.

> ⚠️ Fails when a signing input is empty, which is how a missing secret
> arrives.

> ⚠️ Fails when the directory holds no APK.

> ⚠️ Fails when the Android SDK under `ANDROID_HOME` has no build-tools.
> GitHub's Ubuntu runners ship them.

```yaml
- uses: 8bit-industries/actions/.github/actions/sign-apk@main
  with:
    # Required. The directory of the unsigned APKs, replaced by signed ones.
    apk-directory: app/build/outputs/apk/release
    # Required. The keystore, base64-encoded, its password, and the key.
    keystore-base64: ${{ secrets.ANDROID_KEYSTORE_BASE64 }}
    keystore-password: ${{ secrets.ANDROID_KEYSTORE_PASSWORD }}
    key-alias: ${{ secrets.ANDROID_KEY_ALIAS }}
    key-password: ${{ secrets.ANDROID_KEY_PASSWORD }}
```

No configuration file.
