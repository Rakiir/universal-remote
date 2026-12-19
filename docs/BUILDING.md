# Building and releasing

## Requirements

- JDK 17 (Temurin 17 is what CI and releases use).
- Android SDK with platform 36 (`ANDROID_HOME` or `local.properties` with `sdk.dir=`).
- Nothing else: the Gradle wrapper downloads Gradle 8.14.3 and verifies its SHA-256.

`./gradlew :core:test` works without the Android SDK.

## Builds

| Command | Output |
| --- | --- |
| `./gradlew :app:assembleDebug` | `app/build/outputs/apk/debug/app-debug.apk` (application id `io.github.rakiir.universalremote.debug`, installs next to the release) |
| `./gradlew :app:assembleRelease` | `app/build/outputs/apk/release/app-release-unsigned.apk` (minified with R8) |
| `./gradlew :core:test :app:testDebugUnitTest` | Unit tests |
| `./gradlew :app:connectedDebugAndroidTest` | Instrumented tests on a connected device or emulator |
| `./gradlew :app:lintRelease` | Android lint |
| `python3 scripts/verify_privacy.py` | Privacy checks (run `./gradlew :app:processReleaseMainManifest` first to check the merged manifest) |

## Signed release APK

The build never reads key material from the repository.

1. Create a keystore once and keep it safe and backed up (losing it means users
   cannot update):
   ```sh
   keytool -genkeypair -v -keystore release.jks -alias universal-remote \
     -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Either sign the unsigned APK yourself (recommended, keeps the build reproducible):
   ```sh
   ./gradlew --no-build-cache :app:assembleRelease
   BT="$ANDROID_HOME/build-tools/<version>"
   "$BT/zipalign" -p -f 4 app/build/outputs/apk/release/app-release-unsigned.apk aligned.apk
   "$BT/apksigner" sign --ks release.jks --ks-key-alias universal-remote --out universal-remote.apk aligned.apk
   "$BT/apksigner" verify --print-certs universal-remote.apk
   ```
   or let Gradle sign it by exporting `UR_KEYSTORE_PATH`, `UR_KEYSTORE_PASSWORD`,
   `UR_KEY_ALIAS` and `UR_KEY_PASSWORD` before `./gradlew :app:assembleRelease`.

### GitHub Releases

`.github/workflows/release.yml` runs when a tag `v*` is pushed, or when a
release with a new `v*` tag is published from the GitHub website (Releases >
Draft a new release; works from a phone). It runs the full
CI and verification stage, re-runs the privacy checklist, builds the unsigned
APK, signs it with `apksigner`, and publishes:

- `universal-remote.apk` (stable name used by the README download link)
- `universal-remote-<tag>.apk`
- `universal-remote-unsigned.apk` (for reproducibility checks)
- `SHA256SUMS`, `RELEASE_CHECKLIST.md`, `release-dependencies.txt`

**Real signing is currently turned off** (`RELEASE_SIGNING: "false"` near the
top of `release.yml`). Until it is turned on, release APKs are signed with the
**public test key** in `signing/test-release.jks` (password
`universal-remote-test`, alias `test`), so they install normally. The key is
deliberately public and offers no protection against tampered builds; it only
exists so test releases can be installed and updated. Android only lets an app
update to a build signed with the same key, so moving to the real key requires
uninstalling the test-signed app once (export your configuration first).

To turn real signing on, add these repository secrets and set
`RELEASE_SIGNING` to `"true"`: `UR_KEYSTORE_BASE64` (`base64 -w0 release.jks`),
`UR_KEYSTORE_PASSWORD`, `UR_KEY_ALIAS`, `UR_KEY_PASSWORD`. Before tagging, work
through [RELEASE_CHECKLIST.md](RELEASE_CHECKLIST.md).

### Versioning

The release tag is the version. Tag `v1.2.3` (or `v1.2.3-beta1`) builds with
`-PappVersion=1.2.3`, giving `versionName` `1.2.3` and `versionCode`
`major * 1000000 + minor * 1000 + patch` (here 1002003). Each new tag must be
higher than the last so phones accept it as an update. Builds without
`-PappVersion` are `0.0.0-dev`.

### F-Droid

The project is structured for F-Droid inclusion: FOSS license, no proprietary
dependencies, only Maven Central and Google Maven repositories, no
`dependenciesInfo` blob, Fastlane metadata in `fastlane/metadata/android/`,
and reproducible builds so F-Droid can publish the developer-signed APK. A
metadata file for `fdroiddata` would use `gradle: [yes]`, `subdir: app` and
`AutoUpdateMode: Version`, `UpdateCheckMode: Tags`.

## Dependency management

- Versions live in `gradle/libs.versions.toml`.
- Every resolvable configuration is locked (`dependencyLocking { lockAllConfigurations() }`),
  so the resolved tree is recorded in `app/gradle.lockfile` and `core/gradle.lockfile`.
- After changing versions, run `./gradlew resolveAndLockAll --write-locks` (or the
  *Update lockfiles* workflow from the Actions tab) and commit the lockfiles.
- CI fails if lockfiles are out of date, if a denied library appears, or if a
  runtime dependency group has not been reviewed.
- Only `google()` (restricted to `androidx`, `com.android` and `com.google`
  groups) and `mavenCentral()` repositories are allowed; projects cannot add
  their own repositories.

## Reproducible builds

What makes the release APK reproducible:

- Pinned Gradle distribution (version + SHA-256) and validated wrapper JAR.
- Pinned plugin and library versions plus lockfiles.
- `isPreserveFileTimestamps = false`, `isReproducibleFileOrder = true` for all archives.
- `vcsInfo.include = false` and `dependenciesInfo { includeInApk = false }`.
- Same JDK vendor and major version (Temurin 17) and Android build tools from AGP.
- Release builds with `--no-build-cache`.

CI's *reproducible-build* job builds twice from different directories and
fails on any difference.

To reproduce a published release:

```sh
git clone https://github.com/Rakiir/universal-remote.git && cd universal-remote
git checkout vX.Y.Z
./gradlew --no-build-cache -PappVersion=X.Y.Z clean :app:assembleRelease
sha256sum app/build/outputs/apk/release/app-release-unsigned.apk
# Must match universal-remote-unsigned.apk in SHA256SUMS of that release.
# Or compare against the signed APK, ignoring the signature:
apksigcopier compare --unsigned universal-remote.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

If they differ, check the JDK (`java -version` must be 17), that the checkout is
clean (`git status`), and that no `~/.gradle/init.d` scripts change the build.
Report persistent differences as a bug with the output of `diffoscope`.
