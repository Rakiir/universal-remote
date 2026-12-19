# Universal Remote

A universal remote application for Android. No ads, bloatware, spyware, or credit card required. Just a free universal remote application.

**[⬇ Download the latest APK](https://github.com/Rakiir/universal-remote/releases/latest/download/universal-remote.apk)** · [All releases](https://github.com/Rakiir/universal-remote/releases/latest) · [Checksums](https://github.com/Rakiir/universal-remote/releases/latest/download/SHA256SUMS)

Universal Remote is free and open-source software (GPL-3.0-or-later). You install it, it works. There is nothing to sign up for and nothing to connect to except the devices in your home.

- **No account**, no registration, no API keys, no personal information.
- **No ads, no tracking, no analytics, no telemetry**, no crash reporting that leaves the phone.
- **No cloud.** All data lives in an on-device database. There is no backend server.
- **No internet required.** The app only talks directly to devices on your local network and refuses any internet address in code, not just in a policy.
- **No Google Play Services.** Works on de-Googled phones and installs from GitHub Releases or (soon) F-Droid.
- **You own your data.** Export everything to a JSON file you choose, import it anywhere.

Privacy is enforced by the architecture and checked automatically on every build; see [Privacy verification](#privacy-verification).

## What it does today

| Feature | Details |
| --- | --- |
| Supported devices | Roku players and Roku TVs (Roku External Control Protocol, local HTTP); any device with a simple local HTTP API (your own commands); a built-in Demo TV that needs no network |
| Discovery | SSDP/UPnP and mDNS/DNS-SD on your Wi-Fi only, while the Find devices screen is open |
| Manual setup | Add any device by IP address or local host name (`*.local`, `*.lan`, `*.home.arpa`) |
| Custom remotes | Build button grids mixing commands from several devices |
| Activities | Run a sequence of commands with delays, e.g. "TV on, amp on, HDMI 1" |
| Favorites | Star devices, remotes and activities to keep them on top |
| Backup | Versioned JSON export/import via the system file picker; credentials only if you opt in, encrypted with your password |

Infrared and Bluetooth are not implemented yet; the permissions for them are deliberately not requested until they are.

## Permissions

The app requests the minimum. The release build fails if the merged manifest gains any permission that is not listed here (`scripts/privacy_policy.json`).

| Permission | Why it exists | When it is used |
| --- | --- | --- |
| `android.permission.INTERNET` | Android requires it for **any** socket, including connections to a TV on your own Wi-Fi. It is used exclusively for direct local-device communication: `LocalNetworkPolicy` rejects every destination that is not a private, link-local or loopback address before a socket is opened, redirects are never followed, and host names are only resolved if they are local names. | When you press a button, run an activity, or open Find devices |
| `android.permission.ACCESS_NETWORK_STATE` | Lets the Find devices screen tell you that you are not on Wi-Fi or Ethernet, instead of silently finding nothing. | Only when Find devices is opened |
| `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Not a user permission. AndroidX Core declares it for the app's own internal broadcast receivers so other apps cannot send them broadcasts. It grants nothing. | Internal |

Permissions the app explicitly **does not** have, and actively strips if a library tries to add them: advertising ID (`AD_ID`, Ad Services), location, phone state, wake lock, boot receiver, foreground service. No storage permission is needed either, because backups use the Storage Access Framework.

Planned, only when the matching feature ships: `BLUETOOTH_CONNECT`/`BLUETOOTH_SCAN` (Bluetooth remotes), `TRANSMIT_IR` (phones with an IR blaster), and `NEARBY_WIFI_DEVICES`/local-network access if a future Android version requires it for local discovery.

## Install

> Early releases are signed with a public **test key** while the real release key is being set up. They install and update normally, but when the project switches to its real key you will need to uninstall the app once (export your configuration in Settings first, then import it again). See [docs/BUILDING.md](docs/BUILDING.md#github-releases).

1. Download [universal-remote.apk](https://github.com/Rakiir/universal-remote/releases/latest/download/universal-remote.apk) from the latest release.
2. Optionally verify it: `sha256sum universal-remote.apk` and compare with `SHA256SUMS` in the same release.
3. Open it on your phone and allow installing from your browser or file manager when Android asks.

Android 8.0 (API 26) or newer. Google Play Services are not needed.

For a Roku, turn on **Settings > System > Advanced system settings > Control by mobile apps > Network access** (set to *Default* or *Permissive*).

## Build from source

Requirements: JDK 17 and the Android SDK (platform 36). Everything else is fetched by the Gradle wrapper, whose distribution checksum is pinned.

```sh
git clone https://github.com/Rakiir/universal-remote.git
cd universal-remote
./gradlew :core:test            # pure-Kotlin tests, no Android SDK needed
./gradlew :app:assembleDebug    # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease  # app/build/outputs/apk/release/app-release-unsigned.apk
```

Signed release APKs, dependency locking and updating dependencies are covered in [docs/BUILDING.md](docs/BUILDING.md).

## Reproducible builds

Release APKs are built so that anyone can rebuild them from the tagged source and get the same bytes:

- Gradle wrapper pinned by version **and** SHA-256 (`gradle/wrapper/gradle-wrapper.properties`); the wrapper JAR is validated in CI.
- Every dependency version is pinned in `gradle/libs.versions.toml` and every resolved configuration is locked in `gradle.lockfile` files. CI fails if a lockfile is stale.
- Only Maven Central and Google's Maven repository are allowed (`settings.gradle.kts`).
- Archives are built without file timestamps and with a stable file order.
- No VCS info and no Google-encrypted dependency metadata are embedded in the APK (`vcsInfo.include = false`, `dependenciesInfo { includeInApk = false }`), which is also what F-Droid requires.
- Builds use a fixed JDK (Temurin 17) and the build cache is disabled for releases.
- CI builds the release APK twice from two different directories and fails if the two files differ.

To verify a published release yourself:

```sh
git checkout v0.3.0                                   # the release tag
./gradlew --no-build-cache -PappVersion=0.3.0 clean :app:assembleRelease  # with JDK 17; version = tag without "v"
# Compare everything except the signature with the published APK:
pip install apksigcopier
apksigcopier compare --unsigned universal-remote.apk app/build/outputs/apk/release/app-release-unsigned.apk && echo "Reproduced"
```

Each release also publishes `universal-remote-unsigned.apk`, which should be byte-identical to your local `app-release-unsigned.apk` (`sha256sum` both). Details and troubleshooting: [docs/BUILDING.md#reproducible-builds](docs/BUILDING.md#reproducible-builds).

## Privacy verification

Every push and pull request runs a **verification stage** in [CI](.github/workflows/ci.yml):

| Check | What it proves |
| --- | --- |
| Dependency audit | Lockfiles are current; shipped dependencies are scanned for known vulnerabilities (OSV); every runtime dependency group has been reviewed |
| Privacy release checklist | `scripts/verify_privacy.py` confirms no tracking, advertising, analytics, crash-reporting, cloud or Play Services library is in the dependency tree; only allow-listed permissions are in the merged manifest; no hard-coded internet URLs exist in the sources; no secret is logged; cloud backup is off. The checklist is attached to each run and to every GitHub Release |
| Offline device tests | Instrumented tests run on an emulator **without Google Play Services** and with Wi-Fi and mobile data switched off: create devices, remotes and activities, restart, verify persistence, export and import |
| Reproducible build | Two independent release builds must be byte-identical |

Run the privacy checks locally with `python3 scripts/verify_privacy.py`.

## Project layout

| Path | Contents |
| --- | --- |
| `core/` | Pure Kotlin: device catalog model, backup format and encryption, local-network policy, SSDP parsing, protocol implementations |
| `app/` | Android app: Room database, DataStore, Keystore credential store, discovery, Compose UI |
| `app/src/main/assets/catalog/catalog.json` | Bundled manufacturer, model, protocol and command definitions |
| `scripts/` | Privacy verification and its policy file |
| `docs/` | [Architecture](docs/ARCHITECTURE.md), [building and releasing](docs/BUILDING.md), [backup format](docs/BACKUP_FORMAT.md), [device catalog](docs/DEVICE_CATALOG.md), [release checklist](docs/RELEASE_CHECKLIST.md) |

## Contributing, security and license

- [CONTRIBUTING.md](CONTRIBUTING.md): how to add devices and protocols, and the privacy rules every change must follow.
- [SECURITY.md](SECURITY.md): how to report a vulnerability privately.
- [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)
- [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)

Universal Remote is licensed under the [GNU General Public License v3.0 or later](LICENSE). You may use, study, change and share it; derived versions must stay free software.
