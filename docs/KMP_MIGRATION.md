# Compose Multiplatform migration

> **Historical record — superseded.** This records the migration as it stood
> on 2026-12-10 and is not the current operating guide. Since then the project
> moved to JDK 25, Compose Multiplatform 1.13.0, Inno Setup Windows installers
> (including native Windows ARM64), browser-handled Android updates, and the
> current release/CI gates. Use [`AGENTS.md`](../AGENTS.md) for commands and
> invariants and [`docs/RELEASING.md`](RELEASING.md) for the current release
> process; do not run the MSI/old-toolchain commands below.

Status: **complete migration record** (2026-12-10). The Tauri desktop client
and the legacy Android-only client were removed after the Compose client
reached parity.

## Final layout

```text
apps/client/                 Gradle root for the client
  shared/                    KMP module; Android library + desktop JVM
    src/commonMain/          platform-neutral declarations
    src/jvmCommonMain/       shared UI, view state, uniffi bindings, Coil,
                             updater, filters, stats, time, format helpers
    src/androidMain/         Android actuals (Context, ActivityResult, intents)
    src/desktopMain/         desktop actuals (AWT dialogs, MSI/xdg-open, paths)
  androidApp/                com.android.application; MainActivity + resources
  desktopApp/                JVM entry point + jpackage packaging
crates/filmlogger-rs/        unchanged Rust core
crates/filmlogger-ffi/       uniffi bridge shared by both targets
```

## Decisions

- **UI stack:** Compose Multiplatform 1.12.2, Kotlin 2.5.0, Material 3.
- **Platforms:** Android (minSdk 26), Windows x64, Linux x64 and ARM64.
  Windows ARM64, macOS, iOS, and web are out of scope.
- **Bridge:** uniffi is the only client bridge. Generated Kotlin bindings are
  shared by Android and desktop through `jvmCommonMain`.
- **Updates:** the client checks the public GitHub latest release, verifies a
  signed `SHA256SUMS` manifest (Ed25519), downloads the platform artifact, and
  verifies its SHA-256 before installing.
- **Desktop UX:** one responsive shell. Compact widths use bottom navigation;
  medium/expanded widths use a `NavigationRail`; desktop opens expanded.
- **Linux baseline:** built on Ubuntu 22.04 (glibc 2.35); supported on Ubuntu
  22.04+, Debian 12+, and Fedora 40+.
- **Android continuity:** same application id, signing key, database path, and
  versionCode scheme, so in-place updates preserve user data.

## Platform contracts

| Contract | Android | Windows desktop | Linux desktop |
|---|---|---|---|
| Package id | `ca.jakelandau.filmlogger` | n/a | n/a |
| Database | `<filesDir>/film_logger.db` | `%APPDATA%\ca.jakelandau.filmlogger\watch_log.db` | `$XDG_CONFIG_HOME/ca.jakelandau.filmlogger/watch_log.db` |
| Artifact | signed arm64 APK | `filmlogger-<tag>-windows-x64.msi` | `filmlogger-<tag>-linux-{x64,arm64}.{deb,rpm}` |
| Install/update | Android package installer | `msiexec`, then exit | `xdg-open` the verified package |
| Accessibility | TalkBack semantics | JAB + `jdk.accessibility` | not supported by CMP |

## Phase results

### Phase 0 — toolchain spike

Proved AGP 9.5.1 + Gradle 9.9.1 + Kotlin 2.5.0 + CMP 1.12.2 + JDK 21,
`jvmCommonMain` sharing, host/Android cdylibs, JNA loading, jpackage app-image,
MSI packaging, and `jdk.accessibility`.

### Phase 1 — shared foundation

- Moved the FFI crate to `crates/filmlogger-ffi`.
- Copied the Android UI into `shared/src/jvmCommonMain` with behavior unchanged.
- Added the platform seams: `platform()`, `PlatformBackHandler`,
  `DateTimePickerButton`, `rememberDatabaseFilePicker`, `updateInstaller`, and
  `assetUrl`.
- Switched image loading to Coil 3.6.3 (SVG + OkHttp) and bundled cert/flag
  artwork under `shared/src/jvmCommonMain/resources/assets`.
- Verified the A54 in place: existing database and logs survive, all screens,
  TMDB search, edit/date dialog, document pickers, and back navigation work.
- Shared logic tests run on the desktop JVM.

### Phase 2 — shared UI and adaptive layout

- All screens, strings, filters, stats, time conversion, and format helpers live
  once in `jvmCommonMain`.
- Responsive shell: bottom navigation below 600dp, `NavigationRail` at/above
  600dp; verified on the A54 by temporarily switching to an 800dp-wide display.
- Cert icons/flags use one shared resolver (`OfficialIcons.kt` +
  `CertificationIcons.kt`) and the shared asset tree. They stay in
  `jvmCommonMain/resources` rather than `composeResources/drawable`: CMP does not
  support SVG drawables on Android, and `Res.getUri` returns `jar:` URIs on
  desktop that Coil cannot fetch. `assetUrl` extracts the same files through
  `platform().openAsset` for both targets.
- Added heading semantics to section titles and kept content descriptions on
  icon-only controls.
- TalkBack-relevant semantics verified through `uiautomator`; Windows JAB
  support verified by the packaged runtime (`javaaccessbridge.dll`,
  `windowsaccessbridge-64.dll`).

### Phase 3 — packaging, updates, release pipeline

- Windows MSI (jpackage/WiX) and Linux DEB/RPM target formats configured; the
  packaged app loads the release host cdylib and includes `jdk.accessibility`.
- `GitHubUpdater` checks the latest release, verifies Ed25519
  `SHA256SUMS.sig`, verifies the artifact SHA-256, and selects the platform
  artifact.
- Install steps: Windows `msiexec` + exit, Linux `xdg-open`, Android APK
  installer.
- CI builds/tests the Compose client on Windows x64, Linux x64, and Linux ARM64,
  plus the Android debug APK; release CI builds MSI, DEB, RPM, signed APK, and
  the signed checksum manifest.
- Verified locally: Windows app-image and MSI launch with the release cdylib;
  DEB and RPM build under Fedora WSL with Temurin 21 and contain
  `resources/native/libfilmlogger_rs_ffi.so`.
- Android release signing, package id, DB path, and versionCode behavior are
  preserved.

### Phase 4 — cutover and cleanup

- Deleted `apps/desktop` (Tauri, TypeScript, Vite, vitest, contract tests) and
  `apps/android` (legacy Kotlin/Compose app).
- Removed the Tauri workspace member and Tauri/Node jobs from CI.
- Rewrote `AGENTS.md`, `README.md`, `THIRD_PARTY.md`, `CHANGELOG.md`,
  `docs/RELEASING.md`, and this record.
- Full verification: Rust tests/clippy/fmt, shared client tests, Android
  debug/release builds, desktop app-image/MSI, packaged app launch.

## Verification commands

```sh
cargo test --workspace
cargo clippy --workspace --all-targets -- -D warnings
cargo fmt --all -- --check

cd apps/client
bash ./gradlew :shared:desktopTest
bash ./gradlew :desktopApp:createDistributable -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY"
bash ./gradlew :desktopApp:packageWindowsInstaller -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY"
bash ./gradlew :androidApp:assembleDebug -PtmdbApiKey="$TMDB_API_KEY" -PcargoBin="$(command -v cargo)" -PndkRoot="$ANDROID_NDK_HOME"
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

Historical note: Linux DEB/RPM packaging (`packageDeb`, `packageRpm`) was
replaced by Flatpak, and Windows MSI packaging by Inno Setup; the current
commands are in `AGENTS.md` and `docs/RELEASING.md`.

## Required manual release steps

These require maintainer action:

1. `UPDATE_SIGNING_KEY` is set on the repository from
   `~/.filmlogger/update-signing-key.pem`; the public half is embedded in
   `GitHubUpdater.kt`. If the key is rotated, update both the secret and the
   constant.
2. The existing Android signing secrets and `TMDB_API_KEY` are confirmed (see
   `docs/RELEASING.md`).
3. Push a `v*` tag to run the release workflow. Agents may push prerelease tags
   only (`v0.1.0-beta.3`); stable tags and stable releases are cut by a
   maintainer — see `AGENTS.md`.
4. Verify install/update/uninstall on real Windows x64/ARM64, Android, and
   Flatpak Linux systems after publishing. The local Flatpak smoke test covers
   descriptor install, launch, update, stable publication, and database
   persistence; follow the stable release checklist in `docs/RELEASING.md`
   before a stable tag.

## Known limitations

- Windows installers remain unsigned (no Authenticode certificate); the update
  manifest is signed and verified.
- Linux accessibility is not supported by Compose Multiplatform; TalkBack and
  Windows JAB are supported.
- Linux distribution is Flatpak-only; older DEB/RPM users migrate data through
  the app's Export database / Import database actions.
- macOS, iOS, and web are out of scope for the current Compose client; Windows
  ARM64 and Linux ARM64 are shipped.
