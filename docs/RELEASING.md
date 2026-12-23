# Releasing FilmLogger

Releases are cut from semantic-version tags (`v0.1.0`, `v0.2.0`, …). Pushing
the tag runs `.github/workflows/release.yml`, which builds and attaches:

- Windows x64 and ARM64 Inno Setup installers
  (`filmlogger-<tag>-windows-{x64,arm64}.exe`)
- Linux x64 and ARM64 Flatpak bundles
  (`filmlogger-<tag>-linux-{x86_64,aarch64}.flatpak`)
- Flatpak install descriptors (`filmlogger-beta.flatpakref`,
  `filmlogger-stable.flatpakref` once a stable release exists, and
  `filmlogger.flatpakrepo`)
- Signed Android APK (`filmlogger-<tag>-android.apk`)
- `SHA256SUMS` (SHA-256 of every published artifact)
- `SHA256SUMS.sig` (Ed25519 signature over the checksum file)

The desktop build matrix builds Windows x64/ARM64 natively and Flatpak
`x86_64`/`aarch64` natively on Ubuntu 24.04 runners. Before any package job
runs, the `prepare` job validates that the tag is SemVer-shaped
(`vMAJOR.MINOR.PATCH[-prerelease]`) and that its commit is reachable from
`main`; a `verify` job runs `cargo fmt --check`, clippy, and
`cargo test --workspace`.

## Linux Flatpak repository

Linux releases use Flatpak only. The app id is
`ca.jakelandau.filmlogger`, and the signed OSTree repository is published at:

`https://jakelandau.github.io/filmlogger-rs/flatpak/repo/`

The `flatpak-pages` branch holds the complete GitHub Pages snapshot: that
repository tree, the versionless descriptors, and the small install page. Each
release replaces the branch with a single orphan snapshot and force-pushes it.
Only the current `stable` and `beta` branch tips are kept. The release job then
waits until the public repository serves the new version before it publishes
the GitHub release.

- A prerelease tag updates only the Flatpak `beta` branch and is published as a
  GitHub prerelease. This is the only kind of release an agent may cut.
- A stable tag updates `stable` and advances `beta` to the same content. Stable
  cuts remain human-only.
- The first release in a series is a prerelease, so there is no
  `filmlogger-stable.flatpakref` until the first stable release exists. The
  beta descriptor is always present.
- GitHub Releases carry per-tag `.flatpak` bundles for offline/manual
  installation. Installing a bundle does not configure automatic updates;
  normal installs use the `.flatpakref`, which adds the Pages remote and lets
  Flatpak update the app. Linux builds are Flatpak-only, so the in-app updater
  is disabled on Linux and Settings explains to use the software center or
  `flatpak update ca.jakelandau.filmlogger`.

### GitHub Pages and signing prerequisites

Before the first release that includes Flatpak, a maintainer must:

1. Create the initial Pages branch and enable Pages:
   - create an orphan `flatpak-pages` branch containing `.nojekyll` and push it;
   - in repository Settings → Pages, set **Deploy from a branch** to
     `flatpak-pages` and `/ (root)`.
2. Create the dedicated Flatpak OpenPGP signing key. Do not reuse
   `UPDATE_SIGNING_KEY`; the Flatpak key uses OpenPGP and has different
   rotation consequences.

```sh
gpg --batch --passphrase '' --quick-generate-key \
  "FilmLogger Flatpak signing <maintainer-email>" ed25519 sign 5y
key_id="$(gpg --batch --with-colons --list-secret-keys |
  awk -F: '$1 == "fpr" { print $10; exit }')"
# Keep this offline backup outside the repository.
gpg --armor --export-secret-keys "$key_id" > ~/.filmlogger/flatpak-signing-key.asc
# The public half is committed; scripts embed it in descriptors.
gpg --export "$key_id" > packaging/flatpak/filmlogger.gpg
```

3. Add the ASCII-armored private key as the repository secret
   `FLATPAK_GPG_PRIVATE_KEY`. The script import validates it against the
   checked-in `packaging/flatpak/filmlogger.gpg`; a mismatch fails the job.
   The key is unprotected for batch signing, so restrict the secret and the
   offline backup. Installed Flatpak remotes trust this key indefinitely:
   changing it without a migration plan breaks updates for existing installs.
4. The repository URL above is compiled into `.flatpakref` files and installed
   remotes. If Pages later moves to a custom domain or another host, preserve
   the old URL with redirects.

The Pages repository is under a 1 GB published-site budget. Publishing fails if
the snapshot exceeds 900 MiB (`FLATPAK_PAGES_MAX_BYTES` overrides the limit for
local experiments only). If the bundled JRE makes the snapshot too large, trim
the runtime or move the repository to a CDN; do not silently raise the limit
past what Pages serves.

### Building a Flatpak locally

On Linux with `flatpak`, `flatpak-builder`, `ostree`, `appstreamcli`,
`desktop-file-validate`, GnuPG, and the Flathub runtime/SDK installed:

```sh
flatpak remote-add --user --if-not-exists flathub \
  https://dl.flathub.org/repo/flathub.flatpakrepo
flatpak install -y --user --noninteractive flathub \
  org.freedesktop.Platform//25.08 org.freedesktop.Sdk//25.08

cd apps/client
bash ./gradlew :desktopApp:createDistributable \
  -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY" \
  -PcargoBin="$(command -v cargo)"
cd ../..

mkdir -p flatpak-out
scripts/flatpak/build.sh \
  --version 0.1.0 --date "$(date -u +%F)" --arch x86_64 --branch beta \
  --app-image apps/client/desktopApp/build/compose/binaries/main/app/FilmLogger \
  --work build/flatpak --repo flatpak-out/repo \
  --bundle flatpak-out/filmlogger-linux-x86_64.flatpak
```

`build.sh` needs `GNUPGHOME` containing the signing key,
`FLATPAK_GPG_KEY_ID`, and a public key file (`FLATPAK_PUBLIC_KEY` defaults to
`packaging/flatpak/filmlogger.gpg`). It stages the jpackage app image, validates
the desktop entry and AppStream metadata, builds and signs the Flatpak commit,
updates the test repository, and builds a signed single-file bundle.

The manifest wraps the existing jpackage app image instead of rebuilding Rust,
Gradle, and the JDK inside `flatpak-builder`. The app image keeps its bundled
Temurin 25 runtime; the Freedesktop runtime supplies glibc and desktop
libraries. That makes self-hosted builds simple and close to Windows, at the
cost of a larger bundle and a manifest that is not a from-source Flathub
submission.

`scripts/flatpak/smoke-test.sh` exercises the entire local update path:
descriptor install, Xvfb launch, a new signed snapshot with the old commit
pruned, `flatpak update`, database persistence, and a stable publication that
advances beta, updates the installed beta app, and installs fresh from
`filmlogger-stable.flatpakref`. It removes any installed copy of FilmLogger
from the current user's Flatpak installation, so run it only on a disposable
user or CI runner:

```sh
scripts/flatpak/smoke-test.sh \
  --repo flatpak-out/repo \
  --bundle flatpak-out/filmlogger-linux-x86_64.flatpak \
  --version 0.1.0 --work build/flatpak-smoke
```

### Linux data migration

A Flatpak keeps app data under
`~/.var/app/ca.jakelandau.filmlogger/`. Older DEB/RPM builds kept the database
under `~/.config/ca.jakelandau.filmlogger/watch_log.db`, so it is not picked up
automatically. Before removing an old DEB/RPM install:

1. Open the old app and use **Settings → Export database** to save a copy in
   Documents or Downloads.
2. Install FilmLogger from the beta/stable `.flatpakref`.
3. Use **Settings → Import database** in the Flatpak to load that copy.
4. Uninstall the old DEB/RPM package.

The Flatpak file chooser is not portal-backed yet; the manifest grants access
to the XDG Documents and Downloads directories plus fixed `~/Documents` and
`~/Downloads` fallbacks (created if missing) so export and import work with
localized directory names and on systems without `xdg-user-dirs` configured. A
one-time migration prompt was not added in this branch.

## CI and release checks

`ci.yml` runs Rust tests on Windows x64, Linux x64, and macOS; a Rust 1.89 MSRV
check; `cargo audit`; clippy/fmt/live smoke once on Linux; Compose client tests
and Windows installers on Windows x64/ARM64; Linux app-image packaging on both
architectures; Android lint plus debug and unsigned release assembly; and a
Flatpak job. The Flatpak job builds a signed test bundle on both architectures
with a throwaway OpenPGP key. On x86_64 it also runs the install/launch/pruned
update smoke test and the stable publication path. No production signing secret
is available to pull requests or ordinary CI runs.

Release-only checks add the signed Flatpak repository publication, public
Pages verification, and the signed Android APK. The release `verify` job runs
Rust format, clippy, and workspace tests plus the Compose shared/desktop tests.
The release job stages only the bundles and descriptors as release assets; the
OSTree repository itself lives on Pages. A failed run consumes its tag; fix the
cause and tag the next suffix.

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
| `FLATPAK_GPG_PRIVATE_KEY` | ASCII-armored private key matching `packaging/flatpak/filmlogger.gpg` |

`GITHUB_TOKEN` is provided by Actions and is used to create/update the release
and force-push the `flatpak-pages` snapshot. The workflow needs `contents:
write`; branch protection on `flatpak-pages` must allow the Actions bot to
push, or Pages publication fails.

## Local signing material

The generated material is intentionally outside the repository:

- `~/.filmlogger/filmlogger-release.keystore`
- `~/.filmlogger/release-signing.properties`
- `~/.filmlogger/filmlogger-release.keystore.b64`
- `~/.filmlogger/update-signing-key.pem`
- `~/.filmlogger/update-public-key.der`
- `~/.filmlogger/update-public-key.b64`
- `~/.filmlogger/flatpak-signing-key.asc` (and its offline backup)

None of these are committed. Local release builds read
`release-signing.properties` automatically. `packaging/flatpak/filmlogger.gpg`
is the public Flatpak key only.

## Windows installers and ARM64

Windows packaging uses `jpackage --type app-image` plus Inno Setup, not
jpackage's WiX MSI output. This avoids depending on JDK-8361207
(openjdk/jdk PR 26093), which added native ARM64 MSI packaging only to OpenJDK
master (JDK 29 development) and is not in a GA JDK yet. Both Windows
architectures use the same path:

- x64: `windows-latest` with Eclipse Temurin 25 LTS.
- ARM64: `windows-11-arm` with Microsoft Build of OpenJDK 25 LTS; JNA, Skiko,
  and the Rust core all ship ARM64 binaries.
- Both build the jpackage app image, then compile
  `apps/client/desktopApp/installer/filmlogger.iss` with Inno Setup
  (`ISCC.exe`, preinstalled on the GitHub Windows runners).

The installers are unsigned (no Authenticode certificate yet), but the update
manifest is signed and verified. Windows desktop updates launch one elevated
helper that waits for FilmLogger to exit, runs the new Inno Setup installer
silently, and relaunches the installed executable through Explorer at the
user's normal integrity level. The helper normalizes the trailing backslash in
Inno Setup's `InstallLocation` value before passing it to Explorer; a doubled
separator makes Explorer open Documents instead of the application. The installer's postinstall entry also provides
the interactive "Launch FilmLogger" checkbox. The fixed Inno Setup `AppId`
keeps upgrades in place; do not change it without testing an upgrade over an
installed copy. Prerelease builds from before the Inno Setup transition were
MSI packages and must be uninstalled manually once before installing an Inno
Setup build, because their updater looks only for `.msi` assets.

## Update flow

### Flatpak

Linux builds are Flatpak-only and update through the Pages remote. They never
check GitHub Releases or download an installer in-app, regardless of sandbox
detection:

1. Users install stable or beta from the matching `.flatpakref`.
2. `flatpak update` (or the software center) fetches the signed repository
   summary and switches to the new branch tip. Old snapshots are pruned, but
   OSTree reuses objects already installed locally and fetches only what is
   new.
3. Settings → Updates displays Flatpak update guidance and hides the channel
   selector and "Check for Updates" button. The startup update dialog is not
   shown.

The compiled `APP_VERSION` still comes from the release tag. A Flatpak's
`stable`/`beta` branch is separate from the app's `update_channel` setting, which
only governs the built-in Windows/Android updater.

### Windows and Android

The Windows and Android clients still use `GitHubUpdater.kt`:

1. `GET https://api.github.com/repos/jakelandau/filmlogger-rs/releases/latest`
   for the default channel, or the releases list when Pre-release is selected.
2. Compare the release tag with `APP_VERSION`; ignore older or equal versions.
   The startup check only looks up the release and shows the "Update available"
   dialog when a newer version exists.
3. On Windows, confirmation downloads `SHA256SUMS` and `SHA256SUMS.sig`,
   verifies the Ed25519 signature with the embedded public key, downloads the
   `.exe`, and verifies its SHA-256 before launching the elevated helper.
4. Android opens the release APK URL in the browser; the app does not declare
   `REQUEST_INSTALL_PACKAGES` or launch the package installer. Android verifies
   the APK signing certificate during installation.

The update channel is stored in Settings as `update_channel` (`stable` or
`prerelease`). The startup check stays silent when there is no update or the
network fails. Settings → Check for Updates reports inline status.

## Version rules

Desktop packaging has stricter version rules than the app version: Windows
installer `VersionInfoVersion` is normalized to the numeric base (`0.1.0.0`)
while `AppVersion` and the filename retain the full tag version. Flatpak keeps
the full tag version in its filename, AppStream release metadata, and commit
subject; Flatpak branches are `stable`/`beta`, not per-version branches. The
compiled `APP_VERSION` and Android `versionName` retain the full tag version.

Prereleases are distinguished only by the tag suffix and the GitHub prerelease
flag. A prerelease updates the Flatpak beta branch only and is excluded from
`/releases/latest`, so default-channel Windows/Android clients do not see it.
Installing from `filmlogger-beta.flatpakref` opts a Linux user into prereleases.
A later stable release advances beta to the stable content so beta users can
upgrade without switching branches.

## Cutting a release

### Prerelease

1. Update the changelog and any human-facing release notes as needed (the
   workflow sets build versions from the tag). Leave `## [Unreleased]` in place
   for prereleases. Make sure the Flatpak signing public key and Pages
   prerequisites above are in place.
2. Commit the changes, push to `main`, and wait for CI to be green on that exact
   commit. The release workflow re-validates the tag and runs Rust format,
   clippy, workspace tests, and the Compose shared/desktop tests, but it does
   not replace the full CI matrix.
3. Tag and push a new prerelease suffix (never reuse or force-move a tag):

```sh
git tag v0.1.0-rc.6
git push origin v0.1.0-rc.6
```

The release job updates the beta branch, verifies the public Pages repository,
generates checksums and the Ed25519 signature, and publishes the GitHub
prerelease. Check `gh release view v0.1.0-rc.6 --json isPrerelease,assets` for
the two `.flatpak` bundles, descriptors, Windows installers, APK, and checksum
files. Install the RC from
`https://jakelandau.github.io/filmlogger-rs/flatpak/filmlogger-beta.flatpakref`
on a clean Linux system and confirm updates arrive with `flatpak update`.

### First stable release

Stable tags are human-only; agents may cut prereleases only. Use a stable tag
(for example `v0.1.0`); the workflow updates both `stable` and `beta` and emits
`filmlogger-stable.flatpakref`. Prerelease tags must have a SemVer prerelease
suffix. Before tagging:

1. Rename the `CHANGELOG.md` `Unreleased` section to the release version and
   date (for example `## [0.1.0] - 2026-12-22`) and leave a fresh `Unreleased`
   section above it. Update release notes and the docs to match the release.
2. Confirm every secret and Pages prerequisite in this document is in place,
   and that the CI Flatpak smoke test has exercised the stable publication path
   on the release commit.
3. Complete the manual update matrix:
   - Windows x64 and ARM64: fresh install; update from the previous RC through
     the in-app updater (confirm `0.1.0` outranks the RC, the elevated helper
     installs and relaunches, and the database survives); uninstall.
   - Android: update from the previous RC through the browser APK handoff
     (same signing certificate, increasing `versionCode`, preserved database).
   - Linux Flatpak x86_64 and aarch64: fresh install from
     `filmlogger-stable.flatpakref`; update a beta RC install to the stable
     commit through `flatpak update` (stable also advances beta); confirm the
     database persists and an old rc.1 DEB/RPM database imports through
     Settings if applicable.
   - Accessibility spot check with TalkBack and the Windows screen reader.
4. Decide the Windows signing story: Authenticode-sign the installers, or
   document the SmartScreen warning and SHA-256 verification steps in the
   stable release notes.
5. Commit any remaining changes to `main`, wait for green CI on that exact
   commit, then tag and push:

```sh
git tag v0.1.0
git push origin v0.1.0
```

After the release job succeeds, check
`gh release view v0.1.0 --json isPrerelease,assets` (must not be a prerelease,
and must include `filmlogger-stable.flatpakref`), confirm
`https://api.github.com/repos/jakelandau/filmlogger-rs/releases/latest` returns
`v0.1.0`, and confirm an installed RC sees the update.

## macOS

macOS is out of scope for the Compose client. There is no macOS artifact; add a
notarized jpackage `.dmg` only when an Apple Developer ID is available.
