# FilmLogger

A monorepo for the **FilmLogger** products — a personal film watch-log backed by
the [TMDB API](https://developer.themoviedb.org/docs/getting-started) and
persisted in a single-file SQLite database shared by every client.

| # | Product | Location | Status |
|---|---------|----------|--------|
| 1 | Core library (Rust) | `crates/filmlogger-rs` | Stable |
| 2 | Core FFI bridge (uniffi) | `crates/filmlogger-ffi` | Stable |
| 3 | Compose Multiplatform client (Android + Windows/Linux desktop) | `apps/client` | Stable |
| 4 | Swift foundations (`FilmLoggerKit`, no SwiftUI app yet) | `apps/swift-client` | Foundations / CI smoke-tested on macOS |

The core library (`filmlogger-rs`) records each film you watch — **when**
(device-local wall time translated to UTC via the device's current timezone),
**where** (theatre or home), and other details (notes, denormalized film
metadata). Films are identified by **IMDB ID** (e.g. `tt0137523`), falling back
to the TMDB numeric ID when a film has no IMDB ID. Its TMDB client is a blocking
`reqwest` client, so every client calls it from a worker thread. Android and
desktop share the same Kotlin UI, storage rules, and tests; the only differences
are native chrome, widgets, and platform seams (date/time dialogs, file pickers,
updater install step, accessibility runtime).

## Quickstart (core library)

```sh
# Build
cargo build

# Run tests (domain unit + wiremock HTTP + SQLite round-trip)
cargo test --workspace

# Live smoke test against api.themoviedb.org (needs a TMDB key)
cargo run -p filmlogger-rs --example tmdb_smoke
```

The live smoke test needs the TMDB key **baked in at compile time**. Set
`TMDB_API_KEY` in your build environment — it is captured by `build.rs` and
embedded via `option_env!` (exposed as `TmdbClient::from_compiled_key()` /
`COMPILED_API_KEY`) — then build and run. Either key type works: an **API Read
Access Token** (a JWT, starting with `eyJ`) is sent as a `Bearer` token, and a
legacy **API Key** is sent as `?api_key=`. Obtain the key at
<https://www.themoviedb.org/settings/api>.

- **Locally** — PowerShell: `$env:TMDB_API_KEY = "..."` · bash/zsh:
  `export TMDB_API_KEY="..."` (set before `cargo build` / `cargo run`).
- **GitHub Actions / CI-CD** — store it as a repository **secret** named
  `TMDB_API_KEY`; the CI and release workflows inject it into the build.

`cargo test` needs no key (it uses a local wiremock server); only the live
smoke does. The key never lands in git (it lives in your shell locally and in
a repository secret on CI); `.env` is gitignored.

## Compose client

Prerequisites: JDK 25 LTS, the Android SDK with NDK, the
`aarch64-linux-android` Rust target, and `cargo-ndk`. Windows installer builds
also need Inno Setup (`ISCC.exe`, or pass `-Piscc=...`). The Android build also
needs a TMDB key passed as `-PtmdbApiKey` (Gradle daemons do not inherit shell
variables). On Windows, set `JAVA_HOME` to the JDK 25 install and run the
wrapper through `cmd /c` when `bash` resolves to WSL.

```sh
cd apps/client

# Shared logic tests on the desktop JVM
bash ./gradlew :shared:desktopTest

# Desktop development run
bash ./gradlew :desktopApp:run

# Windows x64/ARM64 installer or app-image
bash ./gradlew :desktopApp:packageWindowsInstaller -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY"

# Linux DEB and RPM (run on Linux)
bash ./gradlew :desktopApp:packageDeb :desktopApp:packageRpm \
  -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY"

# Android debug APK and install (preserves device data)
bash ./gradlew :androidApp:assembleDebug \
  -PtmdbApiKey="$TMDB_API_KEY" \
  -PcargoBin="$(command -v cargo)" \
  -PndkRoot="$ANDROID_NDK_HOME"
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

The Android package id is `ca.jakelandau.filmlogger`; it opens
`<filesDir>/film_logger.db`. Desktop opens
`%APPDATA%\ca.jakelandau.filmlogger\watch_log.db` on Windows or
`$XDG_CONFIG_HOME/ca.jakelandau.filmlogger/watch_log.db` elsewhere. Android
release in-place updates preserve the database as long as the package id and
signing key stay unchanged.

Releases publish Windows x64/ARM64 Inno Setup installers, Linux x64/ARM64 DEB
and RPM, a signed Android APK, and an Ed25519-signed `SHA256SUMS` manifest. The
client verifies the
manifest and artifact before installing. Settings > Updates offers a Default
(or stable) channel and a Pre-release channel. See
[`docs/RELEASING.md`](docs/RELEASING.md) and [`AGENTS.md`](AGENTS.md) for the
full commands and invariants.

### Desktop rendering diagnostics

If the desktop window looks soft on a scaled display, FilmLogger appends one
line per launch to `desktop-diagnostics.log` in the per-user cache folder
(`%LOCALAPPDATA%\ca.jakelandau.filmlogger` on Windows,
`$XDG_CACHE_HOME/ca.jakelandau.filmlogger` elsewhere). Windows uses the OpenGL
Skiko renderer by default when display scaling is fractional (125%, 150%),
because Direct3D softens the client area at those scales. To test a different
renderer, put `OPENGL`, `DIRECT3D`, or `SOFTWARE` in `render-api.txt` in that
folder and restart the app.

## License

Licensed under the [GNU Affero General Public License v3 (or later)](LICENSE).

FilmLogger is a local desktop and Android app, but the AGPL closes the
application-service loophole: anyone who hosts a modified version of this code
as a network service must offer its complete corresponding source to that
service's users. Third-party dependency licenses remain compatible with
AGPL-3.0-or-later; see [`THIRD_PARTY.md`](THIRD_PARTY.md) for the inventory and
the compatibility notes.
