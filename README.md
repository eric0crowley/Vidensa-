# Vidensa

Vidensa is an Android video-compression app with batch-folder processing, configurable output quality, and Persian/English UI. The app uses FFmpegKit (GPL variant) for media processing.

## Requirements

- Android Studio with Android SDK Platform 35
- JDK 17
- Android device/emulator running Android 10 (API 29) or later; the packaged native library targets `arm64-v8a`

## Build and test

```bash
./gradlew assembleDebug
./gradlew test
./gradlew lint
```

Open this directory in Android Studio to build, run, and inspect the app. Debug builds use application ID `com.vidensa.app.debug`, so they can be installed alongside the production app without replacing it. The CI workflow uploads a debug APK and SHA-256 checksum for device testing (artifact retention: 14 days). Release builds are non-debuggable. The release signing key is intentionally **not** included in this repository; configure signing locally as described below before producing a distributable release.

## Release signing

The Gradle build looks for `~/Vidensa-keystore/keystore.properties`. Keep the keystore and this properties file private and backed up securely. The properties file should contain:

```properties
storeFile=/absolute/path/to/your-release-key.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

Release packaging fails closed if the keystore, store password, alias, or key password is missing, or if the keystore file cannot be found. The release variant never falls back to the debug key. Never commit signing keys or passwords.

## Project notes

- Current version: **2.2.0** (version code 22)
- Application ID: `com.vidensa.app`
- Review notes and known intentional Lint warnings: [REVIEW.md](REVIEW.md)
- The source-only repository intentionally excludes APKs, generated build output, local SDK configuration, and private signing material.

## License

The app depends on the GPL-licensed FFmpegKit full-GPL build. Review the dependency and its license obligations before redistributing the app. See the upstream dependency metadata and [FFmpegKit project](https://github.com/arthenica/ffmpeg-kit) for details.
