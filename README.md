# FilmLogger

Do you like watching movies? Do you want to keep track of when you saw them, and what format you saw it in? And do you want to NOT have this data harvested by some cloud-based app owned by a big corporation?

Let me introduce you to FilmLogger. Free and open source, as all good software should be. Currently available for Windows (x86_64/AArch64), Linux (x86_64/AArch64), and Android (AArch64), with macOS, iOS and iPadOS support Coming Soon™️.

NOTE: If you're just a user and have no knowledge of code, stop here and go grab the [latest release](https://github.com/jakelandau/filmlogger-rs/releases)! Pre-release builds (beta and release-candidate) should only be used if you're interested in providing feedback on new changes; please export your logs before installing or updating to a pre-release build, to ensure you do not lose your data.

## Overview

There are four core products made by this repository. Firstly, we have the core backend library, written in Rust for maximum portability, and that is matched with the second product, the bridge where we use UniFFI to generate foreign-language bindings so the Rust library can be consumed by native client apps for different platforms.

These client apps represent the other two core products. For Windows, Linux, and Android, a Kotlin Compose Multiplatform App serves as the client, currently ready to be used. For macOS, iOS, and iPadOS, a native Swift client is in-progress, however I currently lack the hardware necessary for testing, and also have no desire to pay Apple $99 USD per year for the privilege of begging them to put my app in their closed ecosystem.

You used to just be able to download and install a .dmg file on macOS back in my day without the system throwing a shitfit claiming everything is going to explode. iOS and iPadOS have always been hostile in this way, but normal users are going to be terrified to download outside the Mac App Store because of how Apple sets the default settings on their "not-a-PC"s. Anyway, I digress...

## Build Instructions

**Disclosure: These build instructions are LLM-generated. The rest of this README is human-written.**

Want to build from source yourself? Here's what you need.

### Prerequisites

- **Rust** — stable toolchain; the core supports Rust 1.89 and newer.
- **A full JDK 25** — set `JAVA_HOME` to it. You need the full JDK (not just a JRE) for `jpackage`; Eclipse Temurin 25 works on x64 Windows and Linux, and Microsoft Build of OpenJDK 25 is used for Windows on ARM64.
- **Android builds** — Android SDK platform 37.1 and build-tools 37.0.0, an Android NDK (set `ANDROID_NDK_HOME`, `ANDROID_NDK_LATEST_HOME`, or pass `-PndkRoot=...`), the `aarch64-linux-android` Rust target, and `cargo-ndk`:
    ```sh
    rustup target add aarch64-linux-android
    cargo install cargo-ndk --locked
    ```
- **Windows installer** — Inno Setup 6.7 or newer (7 works too), with `ISCC.exe` on `PATH` or install location, or pass `-Piscc=/path/to/ISCC.exe`.
- **Linux Flatpak** — `flatpak`, `flatpak-builder`, `ostree`, `appstreamcli`, `desktop-file-validate`, and GnuPG, plus the `org.freedesktop.Platform//25.08` runtime and `org.freedesktop.Sdk//25.08` SDK from Flathub. The Xvfb smoke test also needs `xvfb-run` (Xvfb and xauth). Packaging runs natively on Linux x86_64 or aarch64 from the jpackage app image. Linux releases are Flatpak only; DEB and RPM packages are no longer produced.
- **Swift foundations (optional)** — macOS with Xcode/Swift 5.9 or newer.

The TMDB key is compiled into the app, not read at runtime. Set `TMDB_API_KEY` in your shell before building, or pass it to Gradle as `-PtmdbApiKey=...` (Gradle daemons do not inherit your shell environment). Either an API key or a Read Access Token works. Without a key the app builds, but fails to open with a missing TMDB API key message.

### Core library

```sh
cargo test --workspace
```

To hit the live TMDB API with a compiled-in key:

```sh
cargo run -p filmlogger-rs --example tmdb_smoke
```

### Compose client (Windows, Linux, Android)

Run these from `apps/client`.

```sh
cd apps/client

# Shared logic + desktop tests
bash ./gradlew :shared:desktopTest :desktopApp:test

# Run the desktop app
bash ./gradlew :desktopApp:run -PtmdbApiKey="$TMDB_API_KEY"
```

On Windows, if `bash` opens WSL instead of using Git Bash, run the wrapper with `cmd /c`, for example:

```bat
cd apps\client
cmd /c "gradlew.bat :shared:desktopTest :desktopApp:test -PtmdbApiKey=%TMDB_API_KEY%"
```

Build the Android debug APK:

```sh
bash ./gradlew :androidApp:assembleDebug \
  -PtmdbApiKey="$TMDB_API_KEY" \
  -PcargoBin="$(command -v cargo)" \
  -PndkRoot="$ANDROID_NDK_HOME"

adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

Build a local Windows installer from `apps/client`:

```sh
bash ./gradlew :desktopApp:packageWindowsInstaller \
  -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY"
```

#### Linux Flatpak

Linux builds are Flatpak only; DEB and RPM packages are no longer produced.

Install the Freedesktop runtime and SDK once:

```sh
flatpak remote-add --user --if-not-exists flathub \
  https://dl.flathub.org/repo/flathub.flatpakrepo
flatpak install --user -y flathub \
  org.freedesktop.Platform//25.08 org.freedesktop.Sdk//25.08
```

From `apps/client`, build the jpackage app image, then return to the repository root:

```sh
bash ./gradlew :desktopApp:createDistributable \
  -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY" \
  -PcargoBin="$(command -v cargo)"
cd ../..
```

`scripts/flatpak/build.sh` signs the Flatpak commit and bundle. For a local test build, create a throwaway OpenPGP key; use the real release key only for actual releases:

```sh
export GNUPGHOME="$PWD/build/flatpak/test-gnupg"
mkdir -p "$GNUPGHOME"
chmod 700 "$GNUPGHOME"
gpg --batch --passphrase '' --quick-generate-key \
  "FilmLogger local test <test@example.invalid>" ed25519 sign 1y
export FLATPAK_GPG_KEY_ID="$(gpg --batch --with-colons --list-secret-keys |
  awk -F: '$1 == "fpr" { print $10; exit }')"
export FLATPAK_PUBLIC_KEY="$PWD/build/flatpak/test-public.gpg"
gpg --batch --export "$FLATPAK_GPG_KEY_ID" > "$FLATPAK_PUBLIC_KEY"

FLATPAK_ARCH="$(flatpak --default-arch)"
scripts/flatpak/build.sh \
  --version 0.1.0 --date "$(date -u +%F)" \
  --arch "$FLATPAK_ARCH" --branch beta \
  --app-image apps/client/desktopApp/build/compose/binaries/main/app/FilmLogger \
  --work build/flatpak/work \
  --repo build/flatpak/repo \
  --bundle "build/flatpak/filmlogger-0.1.0-linux-${FLATPAK_ARCH}.flatpak"
```

The Flatpak manifest wraps the existing jpackage app image, including its bundled JDK runtime, and installs the launcher, desktop entry, AppStream metadata, and icon. `build.sh` validates the desktop entry and metadata, signs an OSTree commit, and writes:

- `build/flatpak/repo` — the signed OSTree repository for the `beta` branch
- `build/flatpak/filmlogger-0.1.0-linux-${FLATPAK_ARCH}.flatpak` — the signed single-file bundle

For local install/update testing, repository publication, the Xvfb smoke test, and release signing details, see [docs/RELEASING.md](docs/RELEASING.md). End users install and update Linux releases from the signed descriptors at `https://jakelandau.github.io/filmlogger-rs/flatpak/`.

Build a signed Android release APK by putting your keystore and signing credentials outside the repository (`ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, or `~/.filmlogger/release-signing.properties`):

```sh
bash ./gradlew :androidApp:assembleRelease \
  -PrequireReleaseSigning=true \
  -PappVersion=0.1.0 -PappVersionCode=1 \
  -PtmdbApiKey="$TMDB_API_KEY" \
  -PcargoBin="$(command -v cargo)" \
  -PndkRoot="$ANDROID_NDK_HOME"
```

The build regenerates the Kotlin UniFFI bindings automatically. Release tags and CI handle platform-specific version normalization and artifact naming; see [docs/RELEASING.md](docs/RELEASING.md) for the release pipeline.

### Swift foundations

From the repository root on macOS:

```sh
bash apps/swift-client/scripts/test.sh
```

This generates the Swift UniFFI bindings and runs the `FilmLoggerKit` tests. There is no SwiftUI app target yet.

**LLM-Generated Segment Ended**

## Maintenance Links

Are you an agent? Go check out [AGENTS.md](AGENTS.md), robot friend! Happy vibecoding to you!

Are you looking for release instructions? Go check them out in [RELEASING.md](docs/RELEASING.md)!

Finally, are you just looking for the [CHANGELOG.md](CHANGELOG.md) file? There you go!

## License

FilmLogger is licensed under the [GNU Affero General Public License v3 (or later)](LICENSE). Even though the client apps are currently just desktop apps, the fact that the backend Rust library COULD be used for a webservice means I do not want to allow some cloud-based app to embrace, extend, extinguish, and thus we are using AGPL rather than just GPL. Follow the license, or else!

Third-party dependencies have their licenses and license compatibility docuemnted in [THIRD_PARTY.md](THIRD_PARTY.md), and all are AGPL-v3.0-or-later compatible.