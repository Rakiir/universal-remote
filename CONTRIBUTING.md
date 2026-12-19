# Contributing

Thanks for helping. Universal Remote exists so people can control their own
devices without giving anything up. Every contribution has to keep it that way.

## Non-negotiable rules

A pull request cannot be merged if it:

1. Adds analytics, telemetry, advertising, tracking, crash reporting that
   leaves the device, or any SDK that does (see the deny-list in
   `scripts/privacy_policy.json`).
2. Requires an account, sign-in, API key, cloud backend or remote database.
3. Contacts any server other than the user's own local devices, including
   "phoning home" for updates, configs or device definitions.
4. Depends on Google Play Services, Firebase or other proprietary SDKs.
5. Adds an Android permission without a documented reason in the README
   permission table and in `scripts/privacy_policy.json`.
6. Logs passwords, tokens, credentials or other secrets.
7. Adds proprietary or copyrighted device databases or IR codes without a
   license that allows redistribution under GPL-3.0-or-later.

CI enforces most of these automatically (see the README's "Privacy verification").

## Getting started

```sh
./gradlew :core:test           # fast, no Android SDK needed
./gradlew :app:assembleDebug   # needs JDK 17 and the Android SDK
python3 scripts/verify_privacy.py
```

## Adding a device or manufacturer

Device definitions are data, kept apart from protocol code. To add a model
that speaks a protocol the app already implements, edit
`app/src/main/assets/catalog/catalog.json` only, bump `catalogVersion`, and
run `./gradlew :core:test` (the catalog is validated by `CatalogTest`). See
[docs/DEVICE_CATALOG.md](docs/DEVICE_CATALOG.md).

## Adding a protocol

1. Implement `DeviceController` in `core/src/main/kotlin/.../core/protocol/`.
   All network access must go through `LocalHttpClient` or another transport
   that calls `LocalNetworkPolicy.requireLocal` before connecting.
2. Register it in `Protocols.IMPLEMENTED` and `ControllerFactory`.
3. Add the protocol and its command sets to `catalog.json`.
4. Add unit tests against a mock device (see `DiscoveryAndProtocolTest`).

## Adding a dependency

Prefer the Android platform or the Kotlin standard library. If a library is
really needed:

1. Check its license is GPL-3.0 compatible and that it makes no network calls
   of its own.
2. Add it to `gradle/libs.versions.toml`.
3. Add its group to `allowed_dependency_groups` in `scripts/privacy_policy.json`
   and document it in `THIRD_PARTY_LICENSES.md`.
4. Refresh lockfiles: `./gradlew resolveAndLockAll --write-locks` (or run the
   *Update lockfiles* workflow) and commit them.

## Database changes

Bump the Room `version` in `AppDatabase`, add a migration, and commit the new
schema JSON from `app/schemas/`. If the backup structure changes, bump
`BackupCodec.CURRENT_FORMAT_VERSION` and add a migration step so old backups
still import.

## Style

Kotlin official code style. Keep user-facing text plain and honest about what
the app does with the network.

By contributing you agree that your contribution is licensed under
GPL-3.0-or-later and that you follow the [Code of Conduct](CODE_OF_CONDUCT.md).
