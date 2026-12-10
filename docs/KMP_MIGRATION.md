# Compose Multiplatform client migration

Status: Phase 0 complete (2026-12-10). Phase 1 next. Branch:
`feat/compose-multiplatform`.

Session handoff: `docs/KMP_HANDOFF.md`.

This document is the working plan for replacing the Tauri desktop client and the
Android-only Kotlin client with one Compose Multiplatform client that targets
Android and desktop (Windows x64 and Linux x64/ARM64). The Rust core and the
database schema stay unchanged.

## Decisions

- **UI stack:** Compose Multiplatform 1.12.x (stable), Kotlin 2.5.x, Material 3.
- **Platforms:** Android (minSdk 26), Windows x64, Linux x64 and Linux ARM64.
  Windows ARM64, macOS, iOS, and web are out of scope.
- **Bridge:** uniffi remains the only client bridge. The Tauri command layer and
  the `ui/src` TypeScript client are removed. Generated Kotlin bindings are
  shared by Android and desktop through a JVM source set.
- **Updates:** the client checks the public GitHub latest release, verifies a
  signed `SHA256SUMS` manifest (Ed25519), downloads the platform artifact, and
  installs it:
  - Windows: run the MSI installer, then exit so the installer can replace the
    app.
  - Linux: hand the verified `.deb`/`.rpm` to the system package handler
    (`xdg-open`); the app never invokes `sudo`/`pkexec`.
  - Android: keep the existing APK download flow; Android verifies the APK
    signature.
- **Accessibility:** bundle `jdk.accessibility`, enable Java Access Bridge for
  the Windows build, and keep Compose semantics in the shared UI. CMP desktop
  accessibility is unsupported on Linux; document that limitation.
- **Desktop UX:** one responsive shell shared with Android tablets/Googlebook.
  Compact widths keep bottom navigation; medium/expanded widths use a
  navigation rail/permanent drawer, with desktop using the expanded layout.
- **Linux support baseline:** build on Ubuntu 22.04 (glibc 2.35) and document
  Ubuntu 22.04+, Debian 12+, and Fedora 40+ as supported. RHEL/Rocky 9 is not
  supported by that build floor unless the build base changes.
- **No legacy desktop migration:** Tauri was never distributed, so the desktop
  database may use a new platform path. Android keeps
  `<filesDir>/film_logger.db`, the application id, and the release signing key
  so an in-place update preserves user data.

## Goals

1. One shared Compose UI and one shared Kotlin implementation of every screen,
   string, formatting rule, filter, statistic, and icon resolver.
2. Feature parity across desktop and Android: Logs, Films, Film page, Add,
   Edit, Stats, Settings, database import/export, TMDB search/metadata, and
   updates.
3. A responsive shell that serves phone, tablet/Googlebook, and desktop from
   one layout hierarchy.
4. A desktop distribution that installs and updates without a webview or
   system WebKit dependency.
5. Android release continuity: same package id, signing key, database path,
   versionCode scheme, and APK update path.
6. One test suite for shared logic; Rust tests, clippy, and fmt stay green.
7. Release automation for Windows MSI and Linux `.deb`/`.rpm` packages with
   signed checksums and a documented Linux compatibility matrix.

## Non-goals

- Changing the Rust core, its schema, migrations, or TMDB behavior.
- Windows ARM64, macOS, iOS, or web builds.
- Silent privileged updates on Linux.
- Buying an Authenticode certificate (Windows installers remain unsigned for
  now; the update manifest is still signed).
- Migrating a Tauri desktop database (none was ever distributed).

## Target layout

```text
apps/client/                 Gradle root for the client
  shared/                    KMP module; Android library + desktop JVM
    src/commonMain/          platform-neutral logic and tests
    src/jvmCommonMain/       shared JVM code: UI, view models, uniffi bindings,
                             Coil, file/update abstractions
    src/androidMain/         Android actuals (Context, ActivityResult, intents)
    src/desktopMain/         desktop actuals (AWT dialogs, installers, paths)
  androidApp/                com.android.application; MainActivity + resources
  desktopApp/                JVM entry point + jpackage packaging
crates/filmlogger-rs/        unchanged
crates/filmlogger-ffi/       planned move from apps/android/rust; shared by both
```

Phase 0 still builds the FFI from `apps/android/rust`; moving it to
`crates/filmlogger-ffi` is the first Phase 1 task.

`apps/android` and `apps/desktop` remain until the Compose client reaches
parity, then both are deleted.

### Source-set rationale

Both targets are JVM. Putting the UI, uniffi DTOs, and JNA bindings in a
`jvmCommonMain` source set shared by `androidMain` and `desktopMain` avoids
wrapping every FFI type in `expect`/`actual`. `commonMain` stays available for
code that could later move to a non-JVM target. Platform seams (file pickers,
back handling, updater install step, app data path, JAB) use small interfaces or
`expect`/`actual` declarations.

The uniffi Kotlin bindings are generated by the host cdylib and written to a
gitignored build directory that is registered as a `jvmCommonMain` source dir.
Android continues to package the JNA AAR; desktop packages the JNA jar.

## Platform contracts

| Contract | Android | Windows desktop | Linux desktop |
|---|---|---|---|
| Package id | `ca.jakelandau.filmlogger` | n/a | n/a |
| Database | `<filesDir>/film_logger.db` | `%APPDATA%\ca.jakelandau.filmlogger\watch_log.db` | `$XDG_CONFIG_HOME/ca.jakelandau.filmlogger/watch_log.db` |
| Artifact | signed universal APK (arm64) | `filmlogger-<version>-windows-x64.msi` | `filmlogger-<version>-linux-{x64,arm64}.{deb,rpm}` |
| Install/update | Android package installer | run MSI, then exit | open package with system handler |
| Accessibility | TalkBack semantics | JAB + `jdk.accessibility` | not supported by CMP |

Also published per release: `SHA256SUMS` and `SHA256SUMS.sig` (Ed25519 over the
checksum file). The public key is embedded in the client; the private key lives
in GitHub Actions secrets and in `~/.filmlogger/` locally, never in git.

## Update flow

1. `GET https://api.github.com/repos/jakelandau/filmlogger-rs/releases/latest`
   with a User-Agent, parse the tag and assets.
2. Compare semantic versions; ignore drafts/prereleases.
3. Download `SHA256SUMS` and `SHA256SUMS.sig`; verify the Ed25519 signature with
   the embedded public key.
4. Download the artifact selected for OS/architecture; verify its SHA-256.
5. Install:
   - Windows: launch the MSI (silent install), then exit the app.
   - Linux: `xdg-open` the verified package and show install guidance.
   - Android: hand the APK to the package installer.
6. Keep the existing UX: silent check on startup, explicit check in Settings,
   progress/error states shared.

No update is installed if the signature or hash check fails.

## Phases

### Phase 0 — toolchain spike (complete)

Goal: create `apps/client` with `shared`, `androidApp`, and `desktopApp`; prove
the version combination; run the shared screen on Windows and the A54; build the
host and Android cdylibs, generate bindings, load them through JNA on both
platforms, and open a database; confirm jpackage app-image/MSI and
`jdk.accessibility`.

Results (2026-12-10):

- **Versions work as-is:** AGP 9.5.1, Gradle 9.9.1, Kotlin 2.5.0, Compose
  Multiplatform 1.12.2, JDK 21. No fallback to AGP 9.4.1 was needed.
- **Shared source sets work:** `commonMain` -> `jvmCommonMain` ->
  `androidMain`/`desktopMain`, with `expect`/`actual` from the JVM-common set.
- **FFI works on both platforms:** the host cdylib generates Kotlin bindings
  into `shared/build/generated/uniffi`; Android packages
  `libfilmlogger_rs_ffi.so` + JNA's `libjnidispatch.so`. The A54 opened its
  existing database through `Logger.open` and reported `2 log(s)`.
- **Desktop works:** `:desktopApp:run` opens the new
  `%APPDATA%\ca.jakelandau.filmlogger\watch_log.db`; the packaged app-image
  loads the cdylib from `app/resources/native`.
- **Packaging works:** `createDistributable` produces a runnable Windows
  app-image; `packageMsi` produces `FilmLogger-0.1.0.msi` (about 66 MB) and
  downloads WiX 3.11 automatically via the Compose plugin.
- **Accessibility module is present:** the runtime image's `release` file lists
  `jdk.accessibility`, and `javaaccessbridge.dll` /
  `windowsaccessbridge-64.dll` are in `runtime/bin`.
- **Android data survived** an in-place `adb install -r` because the package id
  and debug signing key stayed the same. Do not uninstall/clear the A54 app.

Known Phase 0 warnings/gotchas:

- The Compose dependency aliases (`compose.runtime`, `compose.foundation`,
  `compose.material3`, `compose.ui`) are deprecated in CMP 1.12.2 but still
  work. Switch to explicit coordinates during cleanup if desired.
- `createDistributable` can stay UP-TO-DATE after an app-resource change; use
  `--rerun-tasks` (or a clean build) when validating packaged resources.
- The bindgen call warns that `ktlint` is missing; the generated file is still
  valid. Add `--no-format` or install ktlint later.
- The FFI crate is still at `apps/android/rust`; Gradle paths are temporary.
- JNA is `compileOnly` in `jvmCommonMain`, with the jar in `desktopMain` and the
  AAR in `androidMain`, to avoid duplicate native/class packaging.

Exit criteria met: both apps launch and call `Logger.open`/`list`; no Tauri code
has been deleted.

### Phase 1 — shared foundation

- Move the FFI crate to `crates/filmlogger-ffi`; update workspace, Gradle,
  bindgen, and CI paths.
- Move the Android UI into `shared` with behavior unchanged; `androidApp` keeps
  only `MainActivity`, manifest, and resources.
- Add the desktop entry point with the same shared UI.
- Introduce platform seams for data paths, file import/export, date/time input,
  image loading, and the updater.
- Keep the Tauri app working in parallel.

Exit: Android debug build on the A54 is functionally identical; desktop opens
the same screens; shared logic tests run on the JVM.

### Phase 2 — shared UI and adaptive layout

- Port every screen and component to `jvmCommonMain`; delete the TypeScript
  view/state layer from the active build.
- Adopt a responsive shell (`NavigationSuiteScaffold`/window size classes):
  compact bottom navigation, medium/expanded rail or permanent drawer.
- Move cert icons/flags to Compose resources and keep one symbol resolver.
- Upgrade image loading to Coil 3 with an OkHttp engine.
- Replace Android-only date/time dialogs and back handling with shared or
  platform implementations.
- Add accessibility semantics and verify NVDA/JAB on Windows and TalkBack on
  Android.

Exit: parity checklist complete; desktop and tablet use the expanded layout,
phone uses compact; no duplicated strings or formatting logic remain.

### Phase 3 — packaging, updates, release pipeline

- Windows x64 MSI via jpackage/Compose; Linux x64/ARM64 `.deb` and `.rpm` built
  on Ubuntu 22.04; document the compatibility matrix.
- Implement the signed-update client and release signing workflow.
- Replace the CI `ui`/Tauri jobs with client jobs; keep Rust and Android jobs.
- Keep Android release signing/versionCode behavior and APK asset naming.
- Verify install/uninstall/update on Windows and at least one Debian-family and
  one RPM-family distribution (WSL Fedora 43 for RPM; CI Ubuntu for DEB).

Exit: release dry run publishes all assets, the updater installs the next
version, and the Linux packages launch on the documented distros.

### Phase 4 — cutover and cleanup

- Delete `apps/desktop`, `apps/android` (after moving it), the Tauri crate,
  Node/Vite tooling, and the Tauri contract test.
- Update `AGENTS.md`, `README.md`, `THIRD_PARTY.md`, `CHANGELOG.md`,
  `docs/RELEASING.md`, and CI.
- Run the full verification matrix, then remove this document or mark it done.

## Risks

| Risk | Mitigation |
|---|---|
| AGP 9.5.1 is newer than the tested KGP range | Spike first; fall back to AGP 9.4.1/Gradle 9.8.1 if configuration fails |
| JNA cannot find the desktop cdylib after jpackage | Set `jna.library.path` to the app-image resource dir or extract to a writable app dir; test MSI install and dev run |
| Windows MSI updater cannot replace a running app | Launch the installer with the right flags and exit before it runs; test the full round trip |
| Linux package install differs by distro | Keep the app out of privileged installs; hand off to `xdg-open`, publish verified checksums, test DEB and RPM |
| Desktop text/IME/font regressions | Bundle fonts where needed, test CJK/emoji titles and Windows scaling, keep inputs Material 3 |
| Linux accessibility is unsupported by CMP | Document as a known limitation; keep semantic labels for Android/Windows |
| Android release breaks in-place updates | Preserve application id, signing key, DB path, and versionCode semantics; test an upgrade install on a device |
| Shared UI grows desktop-only assumptions | Keep platform seams explicit; verify on the A54 at compact width and on desktop at expanded widths |

## Verification

Per phase, at minimum:

```sh
cargo test --workspace
cargo clippy --workspace --all-targets -- -D warnings
cargo fmt --all -- --check
```

Client:

```sh
# Windows; set JAVA_HOME to the JDK 21 install first.
cmd /c "cd /d apps\client && gradlew.bat :shared:desktopTest"
cmd /c "cd /d apps\client && gradlew.bat :desktopApp:run"
cmd /c "cd /d apps\client && gradlew.bat :desktopApp:createDistributable"
cmd /c "cd /d apps\client && gradlew.bat :desktopApp:packageMsi"
cmd /c "cd /d apps\client && gradlew.bat :androidApp:assembleDebug \
  -PcargoBin=<cargo.exe> -PndkRoot=<ndk> -PtmdbApiKey=<key>"
adb install -r apps\client\androidApp\build\outputs\apk\debug\androidApp-debug.apk
```

The TMDB key is compile-time input. Pass it as `-PtmdbApiKey` from
`~/.filmlogger/tmdb_api_key`; a keyless build fails at `Logger.open` with
`NoCompiledApiKey`. The A54 is the compact-width device; desktop window resizing
covers medium/expanded widths until a tablet/Googlebook target is available.
Linux packaging runs in CI (and optionally WSL Fedora for RPM).

## Open items

- Generate the Ed25519 update key pair and add the private key to GitHub
  secrets; embed only the public key.
- Decide whether to ship an Authenticode certificate later; the current plan is
  an unsigned MSI with a signed update manifest.
- Confirm the MSI silent-install/restart flags and test an actual install,
  upgrade, and uninstall in Phase 3.
- Confirm Debian/RPM dependency metadata (`libc`, `xdg-utils`) from the generated
  packages.
- Replace the Compose dependency aliases that CMP 1.12.2 marks deprecated.
- Wire `createDistributable` to treat `build/appResources` as an input so
  resource changes do not leave the app image stale.
