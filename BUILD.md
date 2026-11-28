# Building PhoneDrive

You need JDK 17 or newer and the Android SDK with platform `android-37.2` (Gradle downloads everything else).
Tell Gradle where the SDK is, once:

```
echo "sdk.dir=$ANDROID_HOME" > local.properties
```

## Debug build

```
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. It installs next to the release build as
`com.nikakvo.phonedrive.debug`.

## Unit tests

```
./gradlew testDebugUnitTest
```

AGP 9 makes unit-test tasks only for the debug build type, so there is no `testReleaseUnitTest`. GitHub Actions
runs the tests and a debug build on every push and pull request (see the Tests badge in the README).

## Signed release build

Either put your keystore into `keystore.properties` in the project root (it is in `.gitignore`):

```
storeFile=/path/to/your.jks
storePassword=...
keyAlias=...
keyPassword=...
```

and run `./gradlew assembleRelease` (APK in `app/build/outputs/apk/release/`), or use `build.sh`:

```
KEYSTORE=/path/to/your.jks KEY_ALIAS=youralias OUT_DIR=~/apk ./build.sh
```

`build.sh` reads the passwords from a file next to the keystore with the same name and `.env`
(`KEYSTORE_PASSWORD=...`, `KEY_PASSWORD=...`, chmod 600) or asks for them, passes them to Gradle as environment
variables (never written to a file), builds the release and copies it to `OUT_DIR` as
`PhoneDrive-<version>-<MMDD-HHMM>.apk`. Its defaults are the author's own keystore and folder.

## Updating libraries

All versions are in `gradle/libs.versions.toml`; the Gradle version is in
`gradle/wrapper/gradle-wrapper.properties`.
