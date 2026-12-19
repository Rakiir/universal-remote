# Third-party licenses

Universal Remote is licensed under GPL-3.0-or-later. It ships only the
libraries below, all under licenses compatible with GPL-3.0. Every runtime
dependency must be listed here before it is added; `scripts/verify_privacy.py`
fails CI for runtime dependency groups that have not been reviewed
(`allowed_dependency_groups` in `scripts/privacy_policy.json`).

Exact versions are in `gradle/libs.versions.toml` and the `gradle.lockfile`
files. Each release also attaches `release-dependencies.txt`, the complete
resolved runtime dependency tree.

## Shipped in the APK

| Component | Maven group(s) | License | Purpose |
| --- | --- | --- | --- |
| Kotlin standard library | `org.jetbrains.kotlin` | Apache-2.0 | Language runtime |
| kotlinx.coroutines | `org.jetbrains.kotlinx` | Apache-2.0 | Background work |
| kotlinx.serialization | `org.jetbrains.kotlinx` | Apache-2.0 | Catalog and backup JSON |
| JetBrains annotations | `org.jetbrains:annotations` | Apache-2.0 | Nullability annotations (compile-time) |
| AndroidX Core, Activity, Lifecycle, SavedState | `androidx.*` | Apache-2.0 | Android app foundations |
| Jetpack Compose (UI, Foundation, Material 3, Runtime) | `androidx.compose.*` | Apache-2.0 | User interface |
| Room | `androidx.room`, `androidx.sqlite` | Apache-2.0 | Local database (uses Android's built-in SQLite, which is public domain) |
| DataStore | `androidx.datastore` | Apache-2.0 | Preferences (includes a shaded copy of Protocol Buffers lite, BSD-3-Clause) |
| Okio | `com.squareup.okio` | Apache-2.0 | File I/O used by DataStore; no network use |
| AndroidX support libraries pulled in by the above (annotation, arch core, collection, concurrent, emoji2, profile installer, startup, tracing, versioned parcelable, etc.) | `androidx.*` | Apache-2.0 | Transitive |
| Guava ListenableFuture | `com.google.guava:listenablefuture` | Apache-2.0 | Transitive (AndroidX); an empty marker artifact |
| JSpecify | `org.jspecify` | Apache-2.0 | Nullability annotations (transitive) |

None of these libraries contain analytics, advertising, tracking or network
code that contacts third parties. Google Play Services and Firebase are not
used and are blocked by the privacy checks.

## Build and test only (not shipped)

| Component | License |
| --- | --- |
| Gradle and Gradle wrapper | Apache-2.0 |
| Android Gradle Plugin, Android SDK build tools, lint | Apache-2.0 |
| Kotlin compiler, Compose compiler plugin, KSP | Apache-2.0 |
| JUnit 4 | EPL-1.0 |
| Hamcrest | BSD-3-Clause |
| AndroidX Test | Apache-2.0 |
| OSV-Scanner (CI) | Apache-2.0 |

## Data and documents

| Item | Source | License / basis |
| --- | --- | --- |
| Roku ECP key names in `catalog.json` | Roku's public External Control Protocol documentation | Interoperability identifiers (facts); no code or text copied |
| Device categories, manufacturer and model names | Written for this project | GPL-3.0-or-later; trademarks belong to their owners and are used only to identify compatible devices |
| `CODE_OF_CONDUCT.md` | Contributor Covenant 2.1 | CC BY 4.0 |
| `LICENSE` | GNU GPL v3 text from the SPDX license list | Verbatim copying permitted |

No proprietary device databases, IR code sets or copyrighted remote
definitions are included. IR codes will only be added from sources whose
license permits redistribution, with attribution recorded here.
