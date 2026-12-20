# Flatpak packaging inputs

These files describe the Linux Flatpak build for FilmLogger
(`ca.jakelandau.filmlogger`). The release pipeline is documented in
[`docs/RELEASING.md`](../../docs/RELEASING.md); scripts live in
[`scripts/flatpak/`](../../scripts/flatpak/).

- `ca.jakelandau.filmlogger.yml` — flatpak-builder manifest. It wraps the
  jpackage app image built by `:desktopApp:createDistributable`; it does not
  rebuild Rust or Gradle inside the sandbox. The app image is supplied as a
  build-time staging source, not a committed binary.
- `launcher.sh` — `/app/bin/filmlogger` wrapper around the jpackage launcher.
- `ca.jakelandau.filmlogger.desktop` — desktop entry.
- `ca.jakelandau.filmlogger.metainfo.xml.in` — AppStream metadata template;
  `scripts/flatpak/build.sh` fills in the release version and date.
- `filmlogger.flatpakrepo.in`, `filmlogger-stable.flatpakref.in`,
  `filmlogger-beta.flatpakref.in` — versionless install descriptors rendered
  with the Pages repository URL and the public Flatpak OpenPGP key.
- `filmlogger.gpg` — the public half of the dedicated Flatpak signing key.
  It is intentionally maintained by the release setup; see
  [`docs/RELEASING.md`](../../docs/RELEASING.md#github-pages-and-signing-prerequisites)
  for generation, the matching `FLATPAK_GPG_PRIVATE_KEY` secret, and Pages
  configuration.

The generated `flatpak-pages` branch is not maintained by hand. Each release
force-pushes a fresh orphan snapshot containing only the current branch tips.
