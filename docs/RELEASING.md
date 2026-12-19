# Releasing FilmLogger

Releases are cut from semantic-version tags (`v0.1.0`, `v0.2.0`, …).
Pushing the tag runs `.github/workflows/release.yml`, which builds and attaches:

- Windows x64 and ARM64 Inno Setup installers
  (`filmlogger-<tag>-windows-{x64,arm64}.exe`)
- Linux x64 and ARM64 DEB and RPM
  (`filmlogger-<tag>-linux-{x64,arm64}.{deb,rpm}`)
- Signed Android APK (`filmlogger-<tag>-android.apk`)
- `SHA256SUMS` (SHA-256 of every published artifact)
- `SHA256SUMS.sig` (Ed25519 signature over the checksum file)

The desktop matrix builds natively on `windows-latest` (x64),
`windows-11-arm` (ARM64), `ubuntu-22.04` (x64), and `ubuntu-22.04-arm`
(ARM64). Before any package job runs, the `prepare` job validates that the tag
is SemVer-shaped (`vMAJOR.MINOR.PATCH[-prerelease]`) and that its commit is
reachable from `main`; a `verify` job runs `cargo fmt --check`, clippy, and
`cargo test --workspace`. The release job downloads every artifact,
computes the checksums, signs them, and publishes the release last. The desktop
client never installs an artifact whose signature or hash check fails; on
Android the browser downloads the APK and Android verifies its signing
certificate before installing. The Android job passes
`-PrequireReleaseSigning=true`, so a missing signing configuration fails before
an unsigned APK can be staged.

## Linux compatibility

Desktop packages are built on Ubuntu 22.04 and do not bundle glibc, so they
require glibc 2.35 or newer. Supported distributions are Ubuntu 22.04+, Debian
12+, and Fedora 40+ (RPM). Keep the Linux release rows on the oldest supported
LTS; moving them to a newer image raises the glibc floor. `ci.yml` builds and
packages the client (`createDistributable` and, on x64, `packageDeb`/`packageRpm`)
on the same images so a newer-glibc-only dependency or packaging regression
fails before a tag is cut. CI also runs Android `lintDebug`/`lintRelease` and
both debug and unsigned release assembly; the release workflow adds the signed
APK check.

Agents may push **prerelease** tags only (for example `v0.1.0-beta.3`); stable
tags and stable releases are cut by a maintainer. The agent procedure lives in
`AGENTS.md`.

## Windows installers and ARM64

Windows packaging uses `jpackage --type app-image` plus Inno Setup, not
jpackage's WiX MSI output. This avoids depending on JDK-8361207 (openjdk/jdk PR
26093), which added native ARM64 MSI packaging only to OpenJDK master (JDK 29
development) and is not in a GA JDK yet. Both Windows architectures use the
same path:

- x64: `windows-latest` with Eclipse Temurin 25 LTS.
- ARM64: `windows-11-arm` with Microsoft Build of OpenJDK 25 LTS; JNA, Skiko,
  and the Rust core all ship ARM64 binaries.
- Both build the jpackage app image, then compile
  `apps/client/desktopApp/installer/filmlogger.iss` with Inno Setup
  (`ISCC.exe`, preinstalled on the GitHub Windows runners).

The installers are unsigned (no Authenticode certificate yet), but the update
manifest is signed and verified. Linux packages are also unsigned by a
repository/distribution key. Android Auto Backup and device transfer exclude
the WAL-mode database files; users move a library between devices with
Settings > Export database and Import database. The fixed Inno Setup `AppId`
keeps upgrades in place; do not change it without testing an upgrade over an
installed copy.
Prerelease builds from before the Inno Setup transition were MSI packages and
must be uninstalled manually once before installing an Inno Setup build, because
their updater looks only for `.msi` assets.

## GitHub Actions secrets

Add these repository secrets before pushing the first tag:

| Secret | Value |
| --- | --- |
| `TMDB_API_KEY` | TMDB API key or Read Access Token |
| `ANDROID_KEYSTORE_BASE64` | Base64 of `filmlogger-release.keystore` |
| `ANDROID_KEYSTORE_PASSWORD` | Android keystore password |
| `ANDROID_KEY_ALIAS` | Android key alias (`filmlogger`) |
| `ANDROID_KEY_PASSWORD` | Android key password |
| `UPDATE_SIGNING_KEY` | Contents of `~/.filmlogger/update-signing-key.pem` |

`GITHUB_TOKEN` is provided by Actions and is used to create/update the release.

## Local signing material

The generated material is intentionally outside the repository:

- `~/.filmlogger/filmlogger-release.keystore`
- `~/.filmlogger/release-signing.properties`
- `~/.filmlogger/filmlogger-release.keystore.b64`
- `~/.filmlogger/update-signing-key.pem`
- `~/.filmlogger/update-public-key.der`
- `~/.filmlogger/update-public-key.b64`

None of these are committed. Local release builds read
`release-signing.properties` automatically.

To set the Android keystore secret:

```sh
cat ~/.filmlogger/filmlogger-release.keystore.b64
```

To set the update-signing secret:

```sh
cat ~/.filmlogger/update-signing-key.pem
```

## Update signing key

The updater verifies an Ed25519 signature over `SHA256SUMS`. The public key is
embedded in `GitHubUpdater.kt` as raw 32-byte base64; the private key exists only
in `~/.filmlogger/update-signing-key.pem` and the `UPDATE_SIGNING_KEY` secret.

Generate a new key pair with OpenSSL 3+:

```sh
openssl genpkey -algorithm ED25519 -out ~/.filmlogger/update-signing-key.pem
openssl pkey -in ~/.filmlogger/update-signing-key.pem -pubout -outform DER \
  -out ~/.filmlogger/update-public-key.der
# The last 32 bytes are the raw public key; base64-encode them and replace
# PUBLIC_KEY_BASE64 in GitHubUpdater.kt.
```

Sign a manifest manually to test interop:

```sh
printf 'abc123  film.apk\n' > /tmp/SHA256SUMS
openssl pkeyutl -sign -rawin \
  -inkey ~/.filmlogger/update-signing-key.pem \
  -in /tmp/SHA256SUMS -out /tmp/SHA256SUMS.sig
```

## Update flow

1. `GET https://api.github.com/repos/jakelandau/filmlogger-rs/releases/latest`
   for the default channel, or
   `GET https://api.github.com/repos/jakelandau/filmlogger-rs/releases?per_page=100`
   when the user selects the Pre-release channel. The pre-release channel picks
   the newest release by semantic version, including prereleases.
2. Compare the release tag with the compiled `APP_VERSION`; ignore older or
   equal versions. A stable release outranks its prereleases, so a
   `v0.1.0-beta.1` install upgrades to `v0.1.0` when both exist. The startup
   check only looks up the release; when a newer version exists, the app shows
   an "Update available" dialog with `Download update` and `Not now`. The
   Settings > Check for Updates button opens the same dialog. Nothing is
   downloaded or installed until the user confirms.
3. On desktop, confirmation downloads `SHA256SUMS` and `SHA256SUMS.sig` and
   verifies the Ed25519 signature with the embedded public key.
4. On desktop, select the artifact for the host (Windows x64/ARM64 Inno Setup
   installer or Linux DEB/RPM for the running distro family), download it, and
   verify its SHA-256.
5. Install:
   - Windows: launch one elevated helper that waits for the app to exit, then
     runs the new Inno Setup installer with
     `/VERYSILENT /SUPPRESSMSGBOXES /NORESTART /CLOSEAPPLICATIONS`
     (`/LOG=<file>` writes `<cache>/updates/update.log`). Inno Setup replaces
     the installed files using its fixed `AppId`, so no MSI uninstall-first
     step is needed. After a successful install the helper finds the installed
     executable through the uninstall registry (`InstallLocation`) and launches
     it through `explorer.exe`, so the new app opens at the signed-in user's
     normal integrity level.
   - Linux: hand the verified package to `xdg-open`; the app never invokes
     `sudo`/`pkexec`.
   - Android: open the release APK URL in the browser; the browser downloads
     it and the user installs it through Android's installer, which verifies
     the APK signing certificate. The app must not declare
     `REQUEST_INSTALL_PACKAGES` or launch the package installer itself, or
     Play Protect flags sideloaded builds as potentially harmful
     self-updaters.

The update channel is stored in Settings as `update_channel` (`stable` or
`prerelease`). The startup check stays silent when there is no update or the
network fails, and prompts with the update dialog when one is available. The
Settings > Updates button reports "up to date" or errors inline.

## Prereleases

Tags with a semver prerelease suffix, such as `v0.1.0-beta.1`, build the same
assets but publish a GitHub prerelease. Prereleases are excluded from
`/releases/latest`, so default-channel clients do not see them.

Desktop packaging has stricter version rules than the app version: Windows
installer `VersionInfoVersion` is normalized to the numeric base (`0.1.0.0`)
while `AppVersion` and the filename retain the full tag version; Linux packages
use a tilde prerelease (`0.1.0~beta.1`) so DEB and RPM accept it. The compiled
`APP_VERSION` and Android `versionName` retain the full tag version.

Prerelease builds from before the Inno Setup transition were MSI packages with
an updater that only selected `.msi` assets. Users on those builds need a
one-time manual uninstall/reinstall to move to the Inno Setup installer; later
updates go through the app. They should not install over the old MSI without
removing it first, to avoid leaving conflicting uninstall entries.

To test a prerelease, push a tag such as `v0.1.0-beta.1`, download the Android
APK from the prerelease assets, and select Settings > Updates > Update channel >
Pre-release to have the built-in updater follow later prereleases.

## Cutting a release

1. Update the project version/changelog and any human-facing release notes as
   needed (the workflow sets the build version from the tag).
2. Commit the changes, push to `main`, and wait for CI to be green on that exact
   commit. The release workflow re-validates the tag and runs Rust format,
   clippy, and tests, but it does not replace the full CI matrix.
3. Tag and push:

```sh
git tag v0.1.0
git push origin v0.1.0
```

The workflow sets `APP_VERSION` and the Android `versionName` from the tag;
Android also uses the Actions run number as `versionCode`. Desktop packages use
the normalized numeric or tilde version described above. For a prerelease, use
a tag such as `v0.1.0-beta.1`; that is the only variant an agent may push (see
`AGENTS.md`), while a stable tag requires a maintainer.

## Windows installer

The Compose Desktop plugin creates the jpackage app image; no WiX toolchain is
used. Local dev/test builds can run on a JDK 17+ toolchain, but packaging and CI
must use a full JDK 25 with `jpackage` (the Android Studio JBR does not include
it). `:desktopApp:packageWindowsInstaller` compiles
`apps/client/desktopApp/installer/filmlogger.iss` with Inno Setup 6.7+/7 to
produce `filmlogger-<version>-windows-<arch>.exe` (or pass `-Piscc=...` to
select `ISCC.exe`). The installer requires administrator elevation, installs to
`Program Files\FilmLogger`, creates a Start menu shortcut, writes an
`InstallLocation` value in its uninstall registry key, and offers a
checked-by-default "Launch FilmLogger" post-install checkbox for interactive
installs. Silent updates skip that checkbox and the updater helper relaunches
the app through `explorer.exe`.

## macOS

macOS is out of scope for the Compose client. There is no macOS artifact; add a
notarized jpackage `.dmg` only when an Apple Developer ID is available.
