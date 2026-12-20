# Third-party libraries and assets

FilmLogger itself is licensed under **AGPL-3.0-or-later**. This file records the
third-party dependencies, materially shipped runtime components, bundled
assets, and build-only tools used by the Rust core, the uniffi bridge, the
Compose Multiplatform client, and the Swift foundations. Each component retains
its own license and is not relicensed by FilmLogger.

## Inclusion policy

- **Direct dependencies** are listed with their exact pinned version.
- **Materially shipped transitive/runtime components** that are packaged in the
  APK, Windows installer, or Flatpak bundle (for example graphics runtimes,
  HTTP/network stacks, or bundled web/PKI data) are listed explicitly or by
  grouped runtime chain.
- **Bundled runtimes** produced by packaging tools (the JDK runtime, Skiko/Skia,
  SQLite) are recorded with the toolchain that bundles them.
- **Bundled assets** have a per-file manifest:
  `apps/client/shared/src/jvmCommonMain/resources/assets/cert-icons/ATTRIBUTION.md`.
- **Build-only tools** are listed separately and are not distributed with
  FilmLogger.

`Cargo.lock` pins Rust transitive crate versions. The Gradle version catalog
(`apps/client/gradle/libs.versions.toml`) pins direct client library/plugin
versions; Gradle dependency locking and dependency verification are not
configured, so transitive Kotlin/JVM versions are resolved from the declared
ranges and recorded below for the material shipped components.

## Rust

Runtime dependencies (statically linked into the cdylib or the desktop native
library):

| Library | Version | License | Source / license link |
|---|---:|---|---|
| Jiff | 1.1.1 | Unlicense OR MIT | <https://crates.io/crates/jiff/1.1.1> |
| reqwest | 0.13.5 | MIT OR Apache-2.0 | <https://crates.io/crates/reqwest/0.13.5> |
| rustls | 0.23.46 | Apache-2.0 OR ISC OR MIT | <https://crates.io/crates/rustls/0.23.46> |
| ring | 0.17.14 | Apache-2.0 AND ISC | <https://crates.io/crates/ring/0.17.14> |
| webpki-root-certs | 1.0.12 | CDLA-Permissive-2.0 | <https://crates.io/crates/webpki-root-certs/1.0.12> |
| rusqlite | 0.44.0 | MIT | <https://crates.io/crates/rusqlite/0.44.0> |
| libsqlite3-sys | 0.41.0 | MIT | <https://crates.io/crates/libsqlite3-sys/0.41.0> |
| SQLite (bundled amalgamation) | via libsqlite3-sys 0.41.0 | Public domain | <https://www.sqlite.org/copyright.html> |
| serde | 1.0.230 | MIT OR Apache-2.0 | <https://crates.io/crates/serde/1.0.230> |
| serde_json | 1.0.157 | MIT OR Apache-2.0 | <https://crates.io/crates/serde_json/1.0.157> |
| thiserror | 2.0.21 | MIT OR Apache-2.0 | <https://crates.io/crates/thiserror/2.0.21> |
| uniffi | 0.33.0 | MPL-2.0 | <https://github.com/mozilla/uniffi-rs/blob/main/LICENSE> |

Materially shipped Rust transitive components (pinned by `Cargo.lock`):

| Component | Version(s) | License |
|---|---|---|
| Tokio runtime | 1.54.2 | MIT |
| Hyper / HTTP stack (`hyper`, `hyper-util`, `http`, `http-body`, `http-body-util`, `tower-http`) | hyper 1.12.0; hyper-util 0.1.21; http 1.5.0; http-body 1.1.0; http-body-util 0.1.5; tower-http 0.6.11 | MIT / MIT OR Apache-2.0 |
| Hyper-rustls / rustls PKI (`hyper-rustls`, `rustls-pki-types`, `rustls-webpki`, `untrusted`) | 0.27.10; 1.15.1; 0.103.16; 0.9.0 | Apache-2.0 OR ISC OR MIT / MIT OR Apache-2.0 / ISC |
| URL / IDN / URL encoding (`url`, `idna`, `serde_urlencoded`, `idna_adapter`) | url 2.5.9; idna 1.1.0; serde_urlencoded 0.7.1; idna_adapter 1.2.1 | MIT OR Apache-2.0 / MIT/Apache-2.0 |
| `bytes`, `futures-util`, `futures-core`, `futures-sink`, `futures-task`, `pin-project-lite` | bytes 1.12.1; futures-* 0.3.34; pin-project-lite 0.2.19 | MIT / MIT OR Apache-2.0 / Apache-2.0 OR MIT |
| Cryptography helpers (`zeroize`, `subtle`, `getrandom`, `ring`) | zeroize 1.9.1; subtle 2.6.1; getrandom 0.2.17 / 0.4.3; ring 0.17.14 | Apache-2.0 OR MIT / BSD-3-Clause / MIT OR Apache-2.0 / Apache-2.0 AND ISC |
| `jiff-core`, `jiff-tzdb`, `jiff-tzdb-platform`, `portable-atomic` | Jiff 1.1.1 / jiff-tzdb 1.0.0; portable-atomic 1.15.0 | Unlicense OR MIT / MIT OR Apache-2.0 |
| `smallvec`, `once_cell`, `cfg-if`, `log`, `parking_lot`, `mio`, `socket2` and other small runtime helpers | resolved in `Cargo.lock` | permissive (MIT / MIT OR Apache-2.0 / BSD-3-Clause) |

CI runs `cargo audit` against `Cargo.lock` using `.cargo/audit.toml`; the only
ignored advisory is the build-only `basic-toml` note below. Generated dependency
and license reports are produced by `scripts/generate-dependency-reports.sh`
and uploaded as the `dependency-reports` CI artifact (`cargo-metadata.json`,
`cargo-tree.txt`, `rust-licenses.tsv`, and `gradle-dependencies.txt`). They are
build outputs and are not committed.

Test-only Rust dependencies (not shipped):

| Library | Version | License | Source / license link |
|---|---:|---|---|
| tokio (test-only) | 1.54.2 | MIT | <https://crates.io/crates/tokio/1.54.2> |
| wiremock (test-only) | 0.6.5 | MIT OR Apache-2.0 | <https://crates.io/crates/wiremock/0.6.5> |
| tempfile (test-only) | 3.27.0 | MIT OR Apache-2.0 | <https://crates.io/crates/tempfile/3.27.0> |

`uniffi_bindgen` (build-only, used by the generated bindings and `bindgen`
example) still pulls the unmaintained `basic-toml` 0.1.10 crate through
`askama`. It is not compiled into the shipped cdylib or client binaries; the
uniffi 0.33 upgrade did not remove it, so it remains a documented build-only
risk to revisit when upstream drops it.

## Swift foundations

`apps/swift-client` has no third-party Swift package dependencies. It uses the
generated UniFFI Swift/C bindings (`FilmLoggerFFI`, MPL-2.0 from uniffi) and
Apple system frameworks (`Foundation`, `XCTest` in tests). Any future SwiftPM
addition must be AGPL-3.0-compatible, recorded here and in `Credits.kt` if it
is shipped, and covered by `Package.swift`/CI. The SwiftUI app target does not
exist yet; the package is a compatibility foundation only.

## Compose Multiplatform client

The client at `apps/client` reuses the Rust core through the
`crates/filmlogger-ffi` uniffi crate. Direct Kotlin/JVM dependencies:

| Library | Version | License | Source / license link |
|---|---:|---|---|
| Kotlin | 2.5.0 | Apache-2.0 | <https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt> |
| Compose Multiplatform (runtime, foundation, ui, animation, material3) | 1.13.0 plugin | Apache-2.0 | <https://github.com/JetBrains/compose-multiplatform/blob/master/LICENSE> |
| Compose Material3 (resolved artifact) | 1.9.0 desktop (`org.jetbrains.compose.material3:material3`) / 1.4.0 Android (`androidx.compose.material3:material3`) | Apache-2.0 | <https://github.com/JetBrains/compose-multiplatform/blob/master/LICENSE> |
| AndroidX Activity Compose | 1.13.0 | Apache-2.0 | <https://developer.android.com/jetpack/androidx/releases/activity> |
| AndroidX Core KTX | 1.19.1 | Apache-2.0 | <https://developer.android.com/jetpack/androidx/releases/core> |
| kotlinx.coroutines | 1.11.0 | Apache-2.0 | <https://github.com/Kotlin/kotlinx.coroutines/blob/master/LICENSE.txt> |
| Coil 3 (compose, SVG, network-okhttp) | 3.7.0 | Apache-2.0 | <https://github.com/coil-kt/coil/blob/main/LICENSE> |
| OkHttp (via Coil's network fetcher) | 4.12.1 | Apache-2.0 | <https://github.com/square/okhttp/blob/master/LICENSE.txt> |
| Okio (via OkHttp) | 3.18.2 | Apache-2.0 | <https://github.com/square/okio/blob/master/LICENSE.txt> |
| Bouncy Castle (desktop Ed25519 update-signature verification) | 1.87 | MIT | <https://www.bouncycastle.org/licence.html> |
| Gson (GitHub release parsing) | 2.15.0 | Apache-2.0 | <https://github.com/google/gson/blob/main/LICENSE> |
| JNA | 5.19.1 | Apache-2.0 OR LGPL-2.1 | <https://github.com/java-native-access/jna/blob/master/LICENSE> |
| UniFFI (Kotlin bindings) | 0.33.0 | MPL-2.0 | <https://github.com/mozilla/uniffi-rs/blob/main/LICENSE> |
| kotlin-test / JUnit 4 (test-only) | 2.5.0 / 4.13.2 | Apache-2.0 / EPL-1.0 | <https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt> |

Materially shipped transitive Kotlin/JVM components resolved for the client:

| Component | Version(s) | License |
|---|---|---|
| AndroidX Lifecycle (`lifecycle-common`, `runtime`, `runtime-compose`, `viewmodel`, `viewmodel-compose`, `process`) | 2.10.0 Android / 2.11.0 desktop, plus JetBrains multiplatform `2.9.6` | Apache-2.0 |
| AndroidX SavedState / NavigationEvent / Collection | savedstate 1.5.0 Android / 1.3.6 JetBrains; navigationevent 1.1.0 Android / 1.1.1 desktop / 1.1.0 JetBrains; collection 1.6.0 | Apache-2.0 |
| kotlinx-serialization-core | 1.7.3 | Apache-2.0 |
| kotlinx.atomicfu | 0.28.0 | Apache-2.0 |
| JetBrains annotations / JSpecify / Error Prone annotations | annotations 23.0.0; jspecify 1.0.0; error_prone_annotations 2.50.0 | Apache-2.0 / Apache-2.0 / Apache-2.0 |
| Skiko (Compose Desktop graphics runtime) | 0.156.1 | Apache-2.0 |
| Skia (native graphics library inside Skiko) | bundled by Skiko 0.156.1 | BSD-3-Clause |

Coil 3.7.0 requires the Compose 1.13 dependency line and moves together with
Compose Multiplatform 1.13.0. Compose runtime, foundation, ui, and material3
coordinates are declared explicitly in the version catalog; the deprecated
Material Icons Core/Extended artifacts are no longer dependencies because the
small set of UI icons is bundled as `ImageVector` artwork in `AppIcons.kt`.
JNA is `compileOnly` in the shared source set and supplied at runtime by each
target (jar 5.19.1 on desktop, AAR 5.19.1 on Android). Bouncy Castle is a
desktop-only dependency used by the desktop `verifyEd25519` actual; it is not
included in the Android APK because Android hands update downloads to the
browser and relies on Android's APK signing verification. Gson, Coil, and JNA
remain shared. The Gradle wrapper distribution checksum is pinned in
`gradle/wrapper/gradle-wrapper.properties`; Gradle dependency verification is
still not configured, so CI's generated dependency reports remain the audit
artifact.

## Bundled runtimes

| Runtime | Bundled by | License / notices |
|---|---|---|
| Eclipse Temurin 25 LTS / Microsoft Build of OpenJDK 25 LTS runtime | `jpackage`/`jlink` inside the Windows x64/ARM64 installers and Linux Flatpak bundles (Temurin on x64/Linux, Microsoft Build on Windows ARM64); includes the JDK's bundled legal notices | GPL-2.0-with-Classpath-Exception |
| Skiko / Skia | Compose Desktop native runtime shipped with the desktop packages and Flatpak bundles | Apache-2.0 / BSD-3-Clause |
| SQLite | compiled into the Rust cdylib through `rusqlite`/`libsqlite3-sys` | Public domain |
| FreeDesktop runtime (`org.freedesktop.Platform//25.08`) | Flatpak runtime dependency installed separately from Flathub, not embedded in the FilmLogger `.flatpak` bundle or Pages repository; supplies glibc and desktop/graphics libraries for the sandbox | Free/open-source components under their respective licenses; see the runtime's installed metadata and licenses |

## Assets and data

The per-file asset manifest is
[`apps/client/shared/src/jvmCommonMain/resources/assets/cert-icons/ATTRIBUTION.md`](apps/client/shared/src/jvmCommonMain/resources/assets/cert-icons/ATTRIBUTION.md).
It covers all 234 SVG assets under `cert-icons/` (180 Wikimedia Commons rating
symbols, one English Wikipedia rating symbol `my_u.svg`, 52 circle-flags
country/region flags, and the project-authored placeholder) and the TMDB logo:

| Asset | Source | License / attribution |
|---|---|---|
| `cert-icons/official/*.svg` | Wikimedia Commons, plus the English Wikipedia local file `my_u.svg`; per-file source page, author, and license in the manifest | Each file retains the license recorded in its manifest row (all but one are public domain; one KMRB symbol is CC BY-SA 4.0). |
| `cert-icons/flags/*.svg` | [HatScripts/circle-flags](https://github.com/HatScripts/circle-flags) (`gh-pages`); per-file source URL in the manifest | MIT, Copyright (c) 2026 HatScripts; full license text in [`cert-icons/CIRCLE_FLAGS_LICENSE.md`](apps/client/shared/src/jvmCommonMain/resources/assets/cert-icons/CIRCLE_FLAGS_LICENSE.md). |
| `cert-icons/not_rated.svg` | Original artwork authored for FilmLogger | AGPL-3.0-or-later; dashed "NR" placeholder announced as "Not rated". |
| TMDB logo | <https://www.themoviedb.org/about/logos-attribution> | Shown in Settings with the exact attribution string in `Credits.kt`: "This product uses the TMDB API but is not endorsed or certified by TMDB. Film metadata and images come from The Movie Database (TMDB)." |
| Film metadata, posters, and backdrops | The Movie Database (TMDB) API | Supplied under the TMDB API terms; not included in this repository. |

## Build-only tools

These tools run in development or CI and are not distributed inside FilmLogger
packages:

| Tool | Version / source | Purpose |
|---|---|---|
| Gradle wrapper | 9.9.4 | Build orchestration |
| Kotlin / Compose Gradle plugins | Kotlin 2.5.0 / Compose Multiplatform 1.13.0 | Compile Kotlin and Compose |
| Android Gradle Plugin (AGP) | 9.5.3 | Android build |
| JDK 25 build toolchain | Eclipse Temurin 25 LTS on x64/Linux; Microsoft Build of OpenJDK 25 LTS on Windows ARM64; includes `jpackage` for packaging | Compile and package JVM apps/Android |
| Android SDK / NDK | platform-tools; compile SDK 37.1; NDK 30.0.15729638 | Android SDK/NDK |
| `cargo-audit` | cargo-audit 0.23.0 (CI security audit) | Audit `Cargo.lock` against RustSec advisories |
| `cargo-ndk` | cargo-ndk 4.x | Build `aarch64-linux-android` cdylib |
| Rust toolchain | stable Cargo/rustc + clippy/rustfmt | Build and lint Rust core/FFI |
| Inno Setup | Inno Setup 6.7.1 on CI runners (6.7+/7 compatible) | Build Windows x64/ARM64 `.exe` installers from the jpackage app image; build-only, not distributed as a tool (installer credits retained via `AppComments`) |
| Flatpak toolchain | `flatpak`, `flatpak-builder`, `ostree`, `appstreamcli` (`appstream`), `desktop-file-validate` (`desktop-file-utils`), and GnuPG on Linux CI runners | Build, sign, validate, and publish the Linux Flatpak bundle and Pages repository; build-only |
| Flathub runtime/SDK | `org.freedesktop.Platform//25.08` and `org.freedesktop.Sdk//25.08` from Flathub | Flatpak runtime dependency and build SDK; not redistributed in FilmLogger artifacts |
| Xcode / Swift | macOS CI Swift 5.9+ | Swift package smoke test |
| GitHub Actions | CI/release workflows | Validation and packaging |

## AGPL-3.0-or-later compatibility

| License | Used by | Compatible with AGPL-3.0-or-later? |
|---|---|---|
| Unlicense OR MIT | Jiff | Yes — permissive, no additional restrictions. |
| MIT OR Apache-2.0 | most Rust crates, Kotlin/Compose/AndroidX libraries | Yes — permissive; Apache-2.0 is GPLv3-compatible and AGPLv3 accepts GPLv3-compatible terms. |
| MIT (HatScripts/circle-flags) | bundled country/region flag SVGs | Yes — permissive; copyright/license notice is bundled in `cert-icons/CIRCLE_FLAGS_LICENSE.md`. |
| Apache-2.0 AND ISC | ring | Yes — permissive. |
| CDLA-Permissive-2.0 | webpki-root-certs (Mozilla CA data) | Yes — permissive data license, no copyleft. |
| ISC / BSD-3-Clause | rustls-webpki, Skia, subtle | Yes — permissive. |
| Zlib | foldhash (via the Rust hash-map stack) | Yes — permissive. |
| MPL-2.0 | uniffi (Rust and generated bindings) | Yes — MPL-2.0 §3.3 explicitly allows a larger work under a secondary license, and AGPL-3.0 is one. The MPL-covered files keep their own license. |
| MIT (Bouncy Castle) | Desktop Ed25519 update-signature verification (not shipped on Android) | Yes — permissive. |
| Public domain | SQLite (bundled via rusqlite) | Yes — no conditions. |
| GPL-2.0-with-Classpath-Exception | bundled Eclipse Temurin / Microsoft Build of OpenJDK 25 LTS runtime | Yes for the combined application: the Classpath Exception permits linking with independent modules under another license (including AGPL-3.0); the JDK runtime remains under GPLv2-with-Classpath-Exception with its bundled legal notices. |
| Inno Setup license | Windows installer build tool (not distributed) | Yes — build-only custom permissive-style license permits any use, including commercial use, with notices retained; commercial purchase is requested but not required. Generated installers are unrestricted. |
| EPL-1.0 | JUnit 4, test-only | Not compatible in a combined distribution (EPL-1.0 has no secondary-license clause), but it is a test dependency: it never enters the APK, Windows installer, or Flatpak bundle, so it does not affect the licensed work. Do not ship JUnit 4 with the binaries. |
| Wikimedia Commons per-file licenses | official rating symbols | Assets are not relicensed by the AGPL; each file stays under its Commons license and requires the attribution recorded in the per-file manifest. |

No dependency in the shipped product is GPL-only or AGPL-3.0-incompatible
outside the separately bundled JDK runtime described above.
