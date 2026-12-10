# Compose Multiplatform handoff

Read this first, then `docs/KMP_MIGRATION.md` for the full plan and
`AGENTS.md` for the repo-wide invariants. This handoff covers the Phase 0
scaffold only; the Tauri desktop app and the existing Android app are still the
shipping products and must keep working.

## State

- Branch: `feat/compose-multiplatform` (based on `main`).
- New project: `apps/client/` (Gradle root; `shared`, `androidApp`,
  `desktopApp`).
- Plan: `docs/KMP_MIGRATION.md`.
- Rust core is untouched. The FFI crate is temporarily still at
  `apps/android/rust`; moving it to `crates/filmlogger-ffi` is the first
  Phase 1 task.
- `apps/desktop` and `apps/android` are untouched and still build.

Phase 0 proved the whole risky path:

- AGP 9.5.1 + Gradle 9.9.1 + Kotlin 2.5.0 + Compose Multiplatform 1.12.2 +
  JDK 21 compile and run.
- `shared` targets Android + JVM (`desktop`) with `commonMain` ->
  `jvmCommonMain` -> platform source sets.
- uniffi bindings are generated from the host cdylib into
  `shared/build/generated/uniffi` (gitignored) and shared by both targets.
- The A54 (serial `RZCW81D02XA`) runs the shared screen, opens its existing
  database through JNA + `libfilmlogger_rs_ffi.so`, and reports `2 log(s)`.
- Windows `:desktopApp:run` opens the new database at
  `%APPDATA%\ca.jakelandau.filmlogger\watch_log.db`.
- `createDistributable` produces a runnable Windows app-image; the packaged
  app loads the cdylib from `app/resources/native`.
- `packageMsi` produces `desktopApp/build/compose/binaries/main/msi/FilmLogger-0.1.0.msi`
  (about 66 MB). The Compose plugin downloads WiX 3.11 automatically.
- The packaged runtime includes `jdk.accessibility`; `javaaccessbridge.dll`
  and `windowsaccessbridge-64.dll` are in `runtime/bin`.

No release, updater, adaptive layout, Compose resources, or imported Tauri
screens exist yet. The current `App()` is a smoke-test screen.

## Environment

- Windows workstation; shell is PowerShell.
- Gradle JVM: `C:\Program Files\Android\openjdk\jdk-21.0.8` (set
  `$env:JAVA_HOME` before Gradle commands; the shell default is not JDK 21).
- Android SDK: `C:\Users\jakel\AppData\Local\Android\Sdk`.
- NDK: `C:\Users\jakel\AppData\Local\Android\Sdk\ndk\30.0.15729638`.
- `cargo`: `C:\Users\jakel\.cargo\bin\cargo.exe`; `cargo-ndk` 4.1.2;
  `aarch64-linux-android` target installed.
- A54: Samsung `SM_A546W`, serial `RZCW81D02XA`, Android 17, arm64-v8a.
  ADB is at `C:\Users\jakel\AppData\Local\Android\Sdk\platform-tools\adb.exe`
  (not on PATH).
- WSL has Fedora 43 but no JDK/rpmbuild yet; Linux packages are a CI job for
  now.
- TMDB key: `~/.filmlogger/tmdb_api_key`. Never print it, commit it, or paste
  it into a tracked file. Pass it to Gradle as `-PtmdbApiKey` read into a
  PowerShell variable. A keyless build succeeds but `Logger.open` fails with
  `NoCompiledApiKey`.

## Commands

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\openjdk\jdk-21.0.8"
$key = (Get-Content "$env:USERPROFILE\.filmlogger\tmdb_api_key" -Raw).Trim()

# Shared tests
cmd /c "cd /d D:\Documents\GitHub\filmlogger-rs\apps\client && gradlew.bat :shared:desktopTest"

# Desktop dev run
cmd /c "cd /d D:\Documents\GitHub\filmlogger-rs\apps\client && gradlew.bat :desktopApp:run"

# Packaged Windows app-image / MSI
cmd /c "cd /d D:\Documents\GitHub\filmlogger-rs\apps\client && gradlew.bat :desktopApp:createDistributable -PtmdbApiKey=$key"
cmd /c "cd /d D:\Documents\GitHub\filmlogger-rs\apps\client && gradlew.bat :desktopApp:packageMsi -PtmdbApiKey=$key"

# Android debug APK
cmd /c "cd /d D:\Documents\GitHub\filmlogger-rs\apps\client && gradlew.bat :androidApp:assembleDebug -PcargoBin=C:\Users\jakel\.cargo\bin\cargo.exe -PndkRoot=C:\Users\jakel\AppData\Local\Android\Sdk\ndk\30.0.15729638 -PtmdbApiKey=$key"

# Install/launch on the A54 (preserves data; do not uninstall)
$adb = "C:\Users\jakel\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb -s RZCW81D02XA install -r D:\Documents\GitHub\filmlogger-rs\apps\client\androidApp\build\outputs\apk\debug\androidApp-debug.apk
& $adb -s RZCW81D02XA shell am start -n ca.jakelandau.filmlogger/.MainActivity
& $adb -s RZCW81D02XA shell uiautomator dump /sdcard/window.xml
& $adb -s RZCW81D02XA shell cat /sdcard/window.xml
```

If the device is asleep, wake/dismiss the keyguard first:

```powershell
& $adb -s RZCW81D02XA shell input keyevent 224
& $adb -s RZCW81D02XA shell wm dismiss-keyguard
& $adb -s RZCW81D02XA shell input swipe 540 2000 540 500 300
```

`uiautomator dump` is the current way to verify Compose text on the phone; the
screen must be unlocked or the dump shows the keyguard/AOD instead.

## Safety

- Do not `adb uninstall ca.jakelandau.filmlogger` or clear its data. It holds
  the user's Android database. `adb install -r` is safe and keeps the data.
- Do not delete `apps/desktop` or `apps/android` until the Compose client
  reaches parity and the cutover phase begins.
- The desktop DB created by the spike is disposable; the real data is on
  Android.
- Do not commit `local.properties`, generated bindings, `build/`, JNI libs, or
  any key material. `.gitignore` covers them; verify with `git status` first.

## Phase 1 starting point

1. Move `apps/android/rust` to `crates/filmlogger-ffi`; update
   `Cargo.toml` workspace members, `apps/client` Gradle paths, bindgen task,
   CI references, and `AGENTS.md` paths.
2. Move the existing Android UI from `apps/android/app/src/main/kotlin/.../ui`
   into `shared/src/jvmCommonMain` with behavior unchanged, leaving
   `androidApp` with `MainActivity`, manifest, and resources only. Keep the
   current Android package id and `film_logger.db` path.
3. Introduce platform seams for: database path, file import/export, date/time
   input, back handling, image loading (Coil 3), update install, and opening
   external URLs. Keep the desktop UI in `desktopApp`/`shared` minimal until
   the Android screens are shared.
4. Run Android unit tests and the A54 smoke check after each step; keep the
   Tauri app compiling in parallel.
5. Add shared logic tests (time, stats, filters, sections, format helpers) in
   `shared/src/jvmCommonTest` and delete the corresponding vitest copies only
   after the shared versions pass.

## Known Phase 0 gotchas

- `createDistributable` can report UP-TO-DATE after a resource change; use
  `--rerun-tasks` when verifying packaged resources.
- The Compose dependency aliases in `shared/build.gradle.kts` are deprecated in
  CMP 1.12.2 but functional. Cleanup later.
- Bindgen warns that `ktlint` is absent; generated bindings still work.
- The shared module disables the default hierarchy template because it declares
  `jvmCommon` edges explicitly. Revisit if iOS/web targets are added.
- JNA is `compileOnly` in `jvmCommonMain`; desktop supplies the jar and Android
  supplies the AAR. This avoids duplicate classes/native libs.
- The desktop dev run gets `jna.library.path` from Gradle; packaged builds use
  `compose.application.resources.dir/native`.

## First files to open

- `docs/KMP_MIGRATION.md`
- `apps/client/shared/build.gradle.kts`
- `apps/client/shared/src/jvmCommonMain/kotlin/ca/jakelandau/filmlogger/App.kt`
- `apps/client/androidApp/build.gradle.kts`
- `apps/client/desktopApp/build.gradle.kts`
- `apps/android/app/src/main/kotlin/ca/jakelandau/filmlogger/ui/MainScreen.kt`
- `apps/android/app/src/main/kotlin/ca/jakelandau/filmlogger/ui/SettingsView.kt`
- `apps/desktop/ui/src/app.ts` and `apps/desktop/ui/src/views/` (reference for
  behavior and strings during the port)
