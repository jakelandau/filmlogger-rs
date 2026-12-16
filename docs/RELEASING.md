# Releasing FilmLogger

Releases are cut from semantic-version tags (`v0.1.0`, `v0.2.0`, …).
Pushing the tag runs `.github/workflows/release.yml`, which builds and attaches:

- Windows x64 MSI (`filmlogger-<tag>-windows-x64.msi`)
- Linux x64 and ARM64 DEB and RPM
  (`filmlogger-<tag>-linux-{x64,arm64}.{deb,rpm}`)
- Signed Android APK (`filmlogger-<tag>-android.apk`)
- `SHA256SUMS` (SHA-256 of every published artifact)
- `SHA256SUMS.sig` (Ed25519 signature over the checksum file)

The desktop matrix builds natively on `windows-latest`, `ubuntu-22.04` (x64),
and `ubuntu-22.04-arm` (ARM64). The release job downloads every artifact,
computes the checksums, signs them, and publishes the release last. The client
never installs an artifact whose signature or hash check fails.

## Linux compatibility

Desktop packages are built on Ubuntu 22.04 and do not bundle glibc, so they
require glibc 2.35 or newer. Supported distributions are Ubuntu 22.04+, Debian
12+, and Fedora 40+ (RPM). Keep the Linux release rows on the oldest supported
LTS; moving them to a newer image raises the glibc floor. `ci.yml` builds and
packages the client on the same images so a newer-glibc-only dependency fails
before a tag is cut.

Agents may push **prerelease** tags only (for example `v0.1.0-beta.3`); stable
tags and stable releases are cut by a maintainer. The agent procedure lives in
`AGENTS.md`.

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
   an "Update available" dialog with `Download & Install` and `Not now`. The
   Settings > Check for Updates button opens the same dialog. Nothing is
   downloaded or installed until the user confirms.
3. On confirmation, download `SHA256SUMS` and `SHA256SUMS.sig`; verify the
   Ed25519 signature with the embedded public key.
4. Select the artifact for the host (Windows x64 MSI, Linux DEB/RPM for the
   running distro family, or Android APK), download it, and verify its SHA-256.
5. Install:
   - Windows: launch one elevated helper that waits for the app to exit,
     uninstalls the installed MSI product, then runs the new MSI with
     `msiexec /i <file> /passive /norestart` (both runs append to
     `<cache>/updates/update.log`). After a successful install the helper
     launches the installed executable through `explorer.exe`, so the new app
     opens at the signed-in user's normal integrity level. Prereleases share
     the MSI ProductVersion, so every prerelease MSI carries the same
     ProductCode; a plain `/i` would be a same-product maintenance no-op.
   - Linux: hand the verified package to `xdg-open`; the app never invokes
     `sudo`/`pkexec`.
   - Android: open the system APK installer; Android verifies the APK
     signature.

The update channel is stored in Settings as `update_channel` (`stable` or
`prerelease`). The startup check stays silent when there is no update or the
network fails, and prompts with the update dialog when one is available. The
Settings > Updates button reports "up to date" or errors inline.

## Prereleases

Tags with a semver prerelease suffix, such as `v0.1.0-beta.1`, build the same
assets but publish a GitHub prerelease. Prereleases are excluded from
`/releases/latest`, so default-channel clients do not see them.

Desktop packaging has stricter version rules than the app version: the Windows
MSI version is normalized to the numeric base (`0.1.0`) and Linux packages use
a tilde prerelease (`0.1.0~beta.1`) so DEB and RPM accept it. The compiled
`APP_VERSION` and Android `versionName` retain the full tag version.

Every prerelease therefore shares the MSI ProductVersion and ProductCode. The
updater removes the installed product before installing a new MSI so the
resulting package always lands cleanly. A build that predates that behavior
(`v0.1.0-beta.3` and earlier) cannot install a same-version MSI over itself:
uninstall FilmLogger first, then run the new MSI once. Later updates go through
the app.

To test a prerelease, push a tag such as `v0.1.0-beta.1`, download the Android
APK from the prerelease assets, and select Settings > Updates > Update channel >
Pre-release to have the built-in updater follow later prereleases.

## Cutting a release

1. Update the project version if needed (the workflow sets it from the tag).
2. Commit the version changes.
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

## Windows MSI

The Compose Desktop plugin uses jpackage and downloads WiX 3.11 automatically.
The MSI is unsigned (no Authenticode certificate yet), but the update manifest
is signed and verified. The `upgradeUuid` in
`apps/client/desktopApp/build.gradle.kts` keeps upgrades in place; do not change
it without testing an upgrade over an installed copy.

After `packageMsi`, the `patchMsiLaunchOption` finalizer runs
`apps/client/desktopApp/scripts/patch-msi.ps1` against the built MSI. It adds
the "Launch FilmLogger" checkbox to jpackage's ExitDialog (checked by default)
and a `LaunchFilmLogger` async custom action published on Finish, so a manual
full-UI install or upgrade can start the app immediately. The in-app updater
uses `msiexec /passive`, which has no ExitDialog and therefore no checkbox.

## macOS

macOS is out of scope for the Compose client. There is no macOS artifact; add a
notarized jpackage `.dmg` only when an Apple Developer ID is available.
