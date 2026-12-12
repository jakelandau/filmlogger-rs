# Third-party libraries and assets

FilmLogger itself is licensed under **AGPL-3.0-or-later**. This file records the
third-party direct dependencies used by the Rust core, the uniffi bridge, and
the Compose Multiplatform client. Resolved transitive dependencies are pinned in
[`Cargo.lock`](Cargo.lock) and the Gradle version catalog; they retain their own
licenses and are not relicensed by FilmLogger.

## Rust

| Library | Version | License | Source / license link |
|---|---:|---|---|
| chrono | 0.4.45 | MIT OR Apache-2.0 | <https://crates.io/crates/chrono/0.4.45> |
| reqwest | 0.12.28 | MIT OR Apache-2.0 | <https://crates.io/crates/reqwest/0.12.28> |
| rusqlite | 0.32.1 | MIT | <https://crates.io/crates/rusqlite/0.32.1> |
| serde | 1.0.229 | MIT OR Apache-2.0 | <https://crates.io/crates/serde/1.0.229> |
| serde_json | 1.0.154 | MIT OR Apache-2.0 | <https://crates.io/crates/serde_json/1.0.154> |
| thiserror | 2.0.21 | MIT OR Apache-2.0 | <https://crates.io/crates/thiserror/2.0.21> |
| uniffi | 0.32.2 | MPL-2.0 | <https://github.com/mozilla/uniffi-rs/blob/main/LICENSE> |
| tokio (test-only) | 1.54.1 | MIT | <https://crates.io/crates/tokio/1.54.1> |
| wiremock (test-only) | 0.6.5 | MIT OR Apache-2.0 | <https://crates.io/crates/wiremock/0.6.5> |
| tempfile (test-only) | 3.27.0 | MIT OR Apache-2.0 | <https://crates.io/crates/tempfile/3.27.0> |

SQLite is compiled from the bundled amalgamation through `rusqlite` /
`libsqlite3-sys`; SQLite itself is in the **public domain**:
<https://www.sqlite.org/copyright.html>.

## Compose Multiplatform client

The client at `apps/client` reuses the Rust core through the
`crates/filmlogger-ffi` uniffi crate. Its direct Kotlin/JVM dependencies:

| Library | Version | License | Source / license link |
|---|---:|---|---|
| Kotlin | 2.5.0 | Apache-2.0 | <https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt> |
| Compose Multiplatform (runtime, foundation, material3, ui, icons) | 1.12.2 | Apache-2.0 | <https://github.com/JetBrains/compose-multiplatform/blob/master/LICENSE> |
| Android Gradle Plugin (build-only) | 9.5.1 | Apache-2.0 | <https://developer.android.com/build/releases/gradle-plugin> |
| AndroidX Activity Compose | 1.12.1 | Apache-2.0 | <https://developer.android.com/jetpack/androidx/releases/activity> |
| AndroidX Core KTX | 1.15.0 | Apache-2.0 | <https://developer.android.com/jetpack/androidx/releases/core> |
| kotlinx.coroutines | 1.11.0 | Apache-2.0 | <https://github.com/Kotlin/kotlinx.coroutines/blob/master/LICENSE.txt> |
| Coil 3 (compose, SVG, network-okhttp) | 3.6.3 | Apache-2.0 | <https://github.com/coil-kt/coil/blob/main/LICENSE> |
| OkHttp (via Coil's network fetcher) | 4.12.0 | Apache-2.0 | <https://github.com/square/okhttp/blob/master/LICENSE.txt> |
| Bouncy Castle (Ed25519 verification) | 1.87 | MIT | <https://www.bouncycastle.org/licence.html> |
| Gson (GitHub release parsing) | 2.15.0 | Apache-2.0 | <https://github.com/google/gson/blob/main/LICENSE> |
| JNA | 5.14.0 | Apache-2.0 OR LGPL-2.1 | <https://github.com/java-native-access/jna/blob/master/LICENSE> |
| UniFFI | 0.32.2 | MPL-2.0 | <https://github.com/mozilla/uniffi-rs/blob/main/LICENSE> |
| kotlin-test / JUnit 4 (test-only) | 2.5.0 / 4.13.2 | Apache-2.0 / EPL-1.0 | <https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt> |

Coil 3 is pinned to 3.6.3 because 3.7.0 requires the Compose 1.13 dependency
line; 3.6.3 matches the client's CMP 1.12.2. JNA is `compileOnly` in the shared
source set and supplied at runtime by each target (jar on desktop, AAR on
Android). The Windows MSI is produced by the JDK's jpackage with WiX 3.11
downloaded by the Compose Gradle plugin; WiX is a build-time tool and is not
distributed with FilmLogger.

## Assets and data

| Asset | Source | License / attribution |
|---|---|---|
| TMDB logo | <https://www.themoviedb.org/about/logos-attribution> | The Movie Database (TMDB) logo attribution; TMDB API is not endorsed or certified by TMDB. |
| Official rating symbols and country flags | Wikimedia Commons; files in `apps/client/shared/src/jvmCommonMain/resources/assets/cert-icons/` | Each file retains the license stated on its Wikimedia Commons file description page. |
| Film metadata, posters, and backdrops | The Movie Database (TMDB) API | Supplied under the TMDB API terms; not included in this repository. |

## AGPL-3.0-or-later compatibility

| License | Used by | Compatible with AGPL-3.0-or-later? |
|---|---|---|
| MIT / MIT OR Apache-2.0 | nearly every Rust crate and npm-style package | Yes — permissive, no additional restrictions. |
| Apache-2.0 | Kotlin, AndroidX, Compose, Coil, OkHttp, Gson, JNA (chosen arm) | Yes — Apache-2.0 is GPLv3-compatible, and AGPLv3 accepts GPLv3-compatible terms. |
| MPL-2.0 | uniffi (Rust and Kotlin bindings) | Yes — MPL-2.0 §3.3 explicitly allows a larger work under a secondary license, and AGPL-3.0 is one. The MPL-covered files keep their own license. |
| MIT (Bouncy Castle) | Ed25519 update-signature verification | Yes — permissive. |
| Public domain | SQLite (bundled via rusqlite) | Yes — no conditions. |
| EPL-1.0 | JUnit 4, test-only | Not compatible in a combined distribution (EPL-1.0 has no secondary-license clause), but it is a test dependency: it never enters the APK, MSI, or DEB/RPM, so it does not affect the licensed work. Do not ship JUnit 4 with the binaries. |
| Wikimedia Commons per-file licenses | rating symbols and country flags | Assets are not relicensed by the AGPL; each file stays under its Commons license and requires the attribution recorded on its file description page. |

No dependency in the shipped product is GPL-only or AGPL-3.0-incompatible.
