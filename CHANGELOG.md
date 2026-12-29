# Changelog

All notable changes to FilmLogger are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

Until the first stable release is cut, changes stay under **Unreleased**;
prerelease tags leave that heading in place. When cutting a stable release,
rename it to the release version and add the date, for example
`## [0.1.0] - 2026-11-15`, and keep a fresh **Unreleased** section above it.

## [Unreleased]

### Added

- One Compose Multiplatform client for Android and desktop (Windows x64/ARM64
  and Linux x64/ARM64), sharing every screen, string, filter, statistic, and
  format helper.
- A responsive shell: bottom navigation at phone width, a navigation rail on
  tablets and desktop windows.
- Signed client updates: the release publishes `SHA256SUMS` and an Ed25519
  `SHA256SUMS.sig`; the client verifies both before installing a Windows
  installer or Android APK.
- Linux x64/ARM64 Flatpak bundles signed by a dedicated OpenPGP key, with a
  signed Flatpak repository on GitHub Pages for stable and beta updates, plus
  Windows x64/ARM64 Inno Setup installer release pipelines.
- Flatpak-aware update settings: a sandboxed Flatpak skips the GitHub update
  check and directs users to Flatpak/software-center updates.
- SQLite schema v3 with a `films` table for metadata, favorites, and user state,
  plus migrations from the original single-table watch log.
- Film library and per-film pages on desktop and Android, including viewing
  history, favorite toggles, metadata refresh, and logging another viewing.
- Add-flow details on both platforms: watched-at date/time, rating, and notes.
- Shared Rust format catalog driving the desktop and Android format pickers,
  with format legality and presentation-flag rules defined once.
- Rich TMDB metadata: cast, collection, overview, tagline, runtime, genres,
  and board certifications.
- Official rating symbols bundled from Wikimedia Commons, with text fallback
  for boards or ratings without an official symbol.
- Official Philippine (MTRCB) rating symbols — G, PG, R-13, R-16, and R-18 —
  on both platforms, so that board renders its artwork instead of rating text.
- A generic "not rated" badge (dashed NR mark, announced as "Not rated")
  replaces the empty space when the selected board has no certification for a
  film, so a missing board value no longer looks like a broken icon.
- Rating badges now name the certifying board's region next to the symbol
  (`PG-13 US`, `13+ CA-QC`, `NR PH`), and screen readers announce it with the
  rating, so a symbol is attributable without opening Settings.
- Log filters and sorting on both platforms, plus paginated search and popular
  film results.
- Expanded statistics breakdowns by month, projection family, screen, medium,
  and presentation flag.
- A Stats breakdown of distinct seen films by their age rating for the board
  selected in Settings, including an unrated bucket.
- Native desktop database import/export dialogs and backup-based export/import.
- CI for the Rust core, Compose client, and Android APK on Windows x64/ARM64
  and Linux x64/ARM64 (with Rust tests also on macOS), plus tagged-release
  builds for Windows x64/ARM64 and Linux x64/ARM64 and a signed Android release
  APK.
- Linux Flatpak builds target the Freedesktop 25.08 runtime on x86_64 and
  aarch64, so distribution glibc and desktop-library versions no longer set
  the compatibility floor.
- Automatic update checks on launch, plus manual “Check for Updates” buttons
  on Windows and Android (Flatpak installs update through Flatpak). Releases
  publish an Ed25519-signed `SHA256SUMS` manifest; the client verifies the
  signature and artifact hash before installing the Windows installer or APK.
- An update-channel setting: Stable follows stable releases, while Pre-release
  also includes prereleases and uses semantic-version precedence to upgrade a
  beta or release candidate to the stable release later.
- Signing and release documentation, including the required Actions secrets.
- Third-party license inventory in `THIRD_PARTY.md`.
- Home-format presentation flags: 3D Blu-ray is labelled and forced to 3D;
  4K Ultra HD Blu-ray can optionally record HFR.
- Settings licenses/credits section and TMDB attribution.
- Film-strip icon for the Films navigation item.
- `CHANGELOG.md` for release-to-release change tracking.
- Stats now uses every field a viewing carries: rating counts, genres, total
  runtime, and first/last viewing dates, plus weekday and hour-of-day
  breakdowns resolved in each log's own time zone.
- Ratings-by-thumbs sorting on the Logs list (up, then down, then unrated,
  with recency as the tie-break).
- Flag and name for every rating board in Settings, and an export/import
  status line.
- Stats period filters (All time, This year, Last 12 months, and earlier years),
  with scoped aggregates computed by the Rust core. Rewatch classification
  keeps using each film's full history.
- Stats coverage and context: unrated viewings, known-runtime, genre, and
  release-year coverage counts, first/last viewing instants, seen-once versus
  rewatched film counts, release-decade and top-rewatched breakdowns, and
  per-year repeat viewings.
- Built-in home formats VHS, Betamax, D-Theatre, VCD, UMD, and Digital purchase,
  grouped in the picker under Disc, Tape, and Digital & broadcast.
- Home cards on the Logs tab and film History now show a category badge (Disc,
  Tape, Digital, Broadcast, or Telecine) instead of a generic Home badge.
- Preemptive Swift foundations in `apps/swift-client`: a `FilmLoggerKit` package
  wrapping the UniFFI facade on a serial background queue, home-format catalog
  grouping/badge helpers, XCTest smoke coverage, and a macOS CI gate that checks
  iOS Rust targets and generates/compiles Swift bindings.
- Stats shows Home formats (Disc, Tape, Digital & broadcast, plus Other for
  legacy custom media) as category bars mirroring Theatre formats, with exact
  Home media grouped beneath by category and share of home viewings.
- The format picker now exposes the catalog's Custom option with text fields for
  unlisted projection technologies, auditoriums, and home media.
- 16mm film is a built-in Film projection option alongside 35mm and 70mm.

### Changed

- Updated the Rust and client toolchains: MSRV 1.89 with Jiff replacing
  unmaintained chrono, reqwest 0.13 (rustls with ring and bundled Mozilla roots),
  uniffi 0.33, rusqlite 0.44 with current bundled SQLite, serde_json 1.0.157,
  url 2.5.9, rustix 1.1.6, serde 1.0.230, and tokio 1.54.2; Gradle 9.9.4, AGP
  9.5.3, Compose Multiplatform 1.13.0 with Coil 3.7.0, JNA 5.19.1, AndroidX
  Core KTX 1.19.1, and AndroidX Activity Compose 1.13.0.
- Moved the client build and desktop runtime to JDK 25 LTS (Temurin on
  x64/Linux, Microsoft Build of OpenJDK on Windows ARM64), verified Android
  builds on JDK 25, and updated the CI/release toolchain accordingly.
- Replaced jpackage's Windows MSI/WiX packaging with Inno Setup installers for
  both x64 and ARM64, including Windows ARM64 app-image builds and in-app
  updates; prerelease MSI installs need a one-time manual uninstall/reinstall to
  move to the Inno Setup installer.
- Settings credits and `THIRD_PARTY.md` now record bundled runtimes (JDK,
  Skiko/Skia), the TLS/PKI stack, and resolved shipped transitive components,
  and the Android compile SDK is 37.1 for current AndroidX/Compose/Coil
  metadata.
- Removed the deprecated Material Icons Extended dependency; navigation, back,
  add, info, settings, search, and list icons are bundled as `ImageVector`
  artwork in `AppIcons.kt`, and Compose dependencies use explicit version-catalog
  coordinates without plugin DSL deprecation warnings.
- Android and desktop now render the same shared Compose UI and use the same
  shared Kotlin logic; only native chrome, widgets, and platform seams differ.
- Desktop packaging moved from Tauri to jpackage app-image packaging plus Inno
  Setup Windows installers and Flatpak for Linux, and no longer depends on a
  webview or system WebKit.
- Update checks use the GitHub latest-release API with a signed SHA-256
  manifest; Android opens the release APK download in the browser for the
  system installer, Windows runs the Inno Setup installer silently and exits,
  and Linux Flatpak builds update through the signed GitHub Pages Flatpak
  remote.
- The project is now licensed under **AGPL-3.0-or-later** instead of
  LGPL-3.0-or-later, so hosting a modified copy as a network service requires
  offering its source to that service's users. Every shipped dependency is
  AGPL-compatible; see the compatibility table in `THIRD_PARTY.md`.
- `rewatch` and `watch_count` are now store-derived projections recomputed from
  each film's chronological viewing history.
- Database import validates the source before replacing live data.
- Android database, network, and TMDB calls run off the main thread.
- Android system back returns to the Logs screen before exiting the app.
- Rating-board icons now use bundled official symbols; the settings board still
  chooses which certification is shown in lists and film pages.
- Desktop and Android now show the same content, actions, strings, and computed
  values on every screen; only native chrome, widget type, and layout differ.
- The film page renders only the selected board's certification, at a larger
  size for legibility, instead of every stored board.
- Viewing times on Android include the short time-zone name, matching desktop.
- Android's document picker accepts any file type for import, so a desktop
  export synced through Drive or Downloads can be chosen.
- Importing a database invalidates each app's cached film and collection data.
- Desktop and Android database and TMDB calls run off the main thread, so a
  list reload, export, or import no longer freezes the window.
- Reading one viewing or one film page no longer loads the whole library, and
  the Stats tab aggregates without hydrating logs, so large databases open
  faster.
- The film-library payload carries only the fields the Films tab and collection
  cards render; full metadata loads with a film page.
- Android now takes its format keys and film keys from the Rust core instead of
  its own tables, so a core key change cannot leave the app behind.
- Android toolchain upgraded to Gradle 9.9.4 and AGP 9.5.3, with AGP's built-in
  Kotlin support replacing the `kotlin-android` plugin and the client on Kotlin
  2.5.0; `lintDebug` passes, with uniffi's generated cleaner exempted from the
  reflection-blind `NewApi` check.
- Stats tab: dropped the first/last-watched line, the most-watched-films table,
  and the auditorium breakdown; ratings now show liked/disliked only as a pie
  chart, projection family is a pie chart, year/month/weekday share one
  switchable view (months labelled `June 2020`), and hourly viewings became four
  time-of-day quadrants from midnight. Total runtime stays on the page.
- The core `Stats` payload drops the now-unused `top_films` and
  `viewings_by_screen` fields and returns months oldest first as labelled
  rows; scoped stats keep first and last viewing instants, unrated rating
  counts, and the reworked rewatch rankings.
- Log cards on both platforms group each viewing in four tiers: title with a
  muted year and a Rewatch tag, the viewing date/time with a Theatre or Home tag,
  the stored format (family badge, summary, flags), then the rating symbol and
  reaction with Edit right-aligned below. The date reads as
  `Mon, 1 Jun 2020 · 08:00`, appending the stored zone id only when it differs
  from the device zone. A film page's History list reuses the same tiers without
  certification or Edit. The rating symbol shrinks to 24px on cards, and the
  thumbs emoji carries a Liked/Disliked word so no signal relies on the image
  alone.
- The projection-family pie no longer counts home viewings (the venue cards
  already separate theatre from home), and the certification badge lost its dark
  pill: the symbol is sized by height with its natural width, so wide boards like
  MPA PG-13 stay legible on both platforms.
- Stats: time of day is now a fourth option in the switchable "Viewings over
  time" section, a Theatre/Home pie chart shows the venue split, and the runtime
  line reads "Total film runtime watched:" centred under the cards.
- The Stats month view now aggregates viewings by calendar month across all
  years, January-first without years, and the "Time of day" option is labelled
  "Time".
- Film pages show Favorite only for seen films and Bucket List only for unseen
  films, with equally sized action buttons and "Log a viewing" for a first
  viewing.
- Film pages show the cast as a horizontally scrolling row of portrait cards
  with the actor's name and character below each photo.
- Release tags with a prerelease suffix now publish as GitHub prereleases, with
  Windows installer numeric versions normalized separately from the tag.
- The Films tab puts its search field and Search TMDB button on one row at
  600 dp and wider, with Favorites below the section chips, and wide-screen
  navigation rail items are vertically centred.
- Windows uses the OpenGL Skiko renderer by default when display scaling is
  fractional (125% or 150%), where the Direct3D backend softened the whole
  client area; `render-api.txt` or `FILMLOGGER_RENDER_API` can force
  `DIRECT3D` or `SOFTWARE`.
- A newer release now shows an "Update available" dialog with Download &
  Install / Not now (from the startup check and Settings) instead of
  downloading and launching the installer automatically on launch.
- The Logs and Films tabs lay out two cards per row at 600 dp and wider;
  narrow screens keep one card per row.
- The Stats tab is now grouped into At a glance, When you watch, How you watch,
  What you watch, and More about your viewing. Counts appear with named
  denominators and percentages, pies are replaced by split and horizontal bars,
  first/repeat viewings are stacked by year, calendar months and all weekday
  and time-of-day buckets stay visible including empty ones, and wide layouts
  use two columns with four KPI tiles. Empty periods offer a clear next step
  instead of zero-filled cards.
- Stats uses colour consistently across categories: venue splits, theatre and
  home format groups, home-media details, ratings, flags, charts, ranked rows,
  and charts each have distinct swatches while keeping text labels and counts.
- On Windows the built-in update helper relaunches FilmLogger through Explorer
  after a successful install, so the updated app opens at the user's normal
  integrity level.
- CI keeps macOS Rust tests as an Apple-compatibility gate, adds iOS target
  checks and the Swift smoke test, cancels stale PR runs, runs desktop tests on
  Windows/Linux x64 only, and drops redundant Rust platform rows and the empty
  Android unit-test task.
- A per-asset attribution manifest under `cert-icons/ATTRIBUTION.md`, linked
  from `THIRD_PARTY.md` and checked by `AssetAttributionTest`, records verified
  source/author/license metadata for all 181 official rating symbols (180 from
  Wikimedia Commons and `my_u.svg` from English Wikipedia), the MIT-licensed
  `HatScripts/circle-flags` source for all 52 country/region flags (with
  license text in `CIRCLE_FLAGS_LICENSE.md`), the project-authored not-rated
  placeholder, and the TMDB logo.
- Pre-migration database backups: opening an older-schema database writes a
  consistent SQLite backup beside it before migrating, keeps the three newest
  backups, and reports the backup path if migration fails.
- CI now enforces the Rust 1.89 MSRV, runs RustSec `cargo audit` with a
  documented build-only advisory exception, and uploads generated Rust/Gradle
  dependency and license reports as an artifact.

- Client refresh now uses one locked `AppSnapshot` call that decodes logs once
  for both the log list and all-time stats, instead of separate list/films/
  stats/settings/boards calls that could interleave with writes.
- Migration/backup failures surface a user-facing error with the backup path,
  and FFI count conversions saturate consistently.
- Android builds no longer ship Bouncy Castle in the APK; Ed25519 update
  verification is a desktop-only actual. The Gradle wrapper distribution
  checksum is pinned.
- CI now builds and smoke-tests the Linux Flatpak on both architectures and
  runs Android lint plus debug/release assembly; the release workflow validates
  the SemVer tag and `main` ancestry and runs a Rust format/clippy/test verify
  job before publishing.
- The update-channel picker labels the default channel "Stable" instead of
  "Default", with helper text clarifying that Pre-release includes beta and
  release-candidate builds.

### Removed

- The Tauri desktop app, its TypeScript/Vite/vitest UI, updater plugins, and
  contract tests.
- The legacy Android-only Kotlin/Compose app; `apps/client/androidApp` replaces
  it with the same package id and database path.
- Node/npm tooling and the Tauri release jobs.
- Film tags from the UI, Rust API, FFI surface, and database schema.
- The duplicate in-content back link on Android's film screen; the app bar's
  back arrow is the single back affordance.

### Fixed

- Wide Logs and Collections layouts no longer leave vertical gaps under shorter
  cards: both use a staggered two-column layout, matching the Stats tab's
  independent columns.
- Windows in-app updates relaunch FilmLogger instead of opening Documents: the
  update helper normalizes Inno Setup's trailing `InstallLocation` backslash
  before handing the executable path to Explorer.
- 4DX and Ultra 4DX auditoria can now be logged in 2D: those screens no longer
  force the 3D flag, the picker leaves 3D optional, and log badges show 3D only
  for 3D viewings.
- Android release APKs no longer declare `REQUEST_INSTALL_PACKAGES` or launch
  the system APK installer in-app. Updates open the release APK download in the
  browser so Google Play Protect does not flag sideloaded builds as potentially
  harmful self-updaters.
- The macOS Swift package manifest now declares its C target `sources` before
  `publicHeadersPath`, unblocking the Apple compatibility CI smoke test.
- Stored chrono-era watch-log JSON and RFC 3339 FFI timestamps remain readable
  after the Jiff migration, with explicit compatibility tests.
- Updated the yanked `pin-project-lite` 0.2.17 transitive crate to 0.2.19,
  caught by the new RustSec audit gate.
- Invalid database imports no longer replace the live database.
- Exporting over the live database path is rejected instead of deleting it.
- Deleting a viewing correctly recounts the remaining viewings as rewatches or
  first viewings.
- Bundled SVG icons (rating symbols, flags, and the TMDB logo) render on the
  desktop build; assets are handed to Coil as `file:///…` URLs, the only form
  its file fetcher matches.
- The TMDB logo keeps its colour gradient on desktop and CSS-styled rating
  icons keep their fills: bundled SVGs now use presentation attributes because
  Skia ignores `<style>` classes. Extracted assets are versioned by app version
  so a refreshed icon is not shadowed by an older build's cache.
- Opening the database import/export dialog no longer exits the app with a
  fatal coroutine exception caused by blocking the Compose dispatcher.
- Format summaries and legality checks no longer drift between desktop and
  Android because both consume the Rust catalog.
- Legacy logs with custom formats and legacy metadata remain readable.
- TMDB request failures no longer expose the API key or request URL; the client
  shows a generic connection message instead.
- Error banners clear when a new request starts or the screen changes instead of
  staying on screen indefinitely.
- Desktop packages and application windows now use the FilmLogger film-reel icon
  on Windows and Linux.
- Desktop database import/export uses a Swing file chooser, avoiding a JVM crash
  in the native AWT dialog.
- Database imports are migrated and fully validated in a temporary copy before
  the live database is touched, migrations run transactionally, and export/import
  reject live SQLite companion files.
- A viewing's format no longer stays bound to the previous venue after switching
  between Theatre and Home.
- The Edit viewing screen no longer offers a title field that TMDB-owned film
  metadata would overwrite on save; edits are saved from a copy rather than
  mutating list state.
- Notes can be entered in Add/Edit and are shown on log cards and film history.
- Settings reload immediately after a database import, and a corrupted loading
  label was corrected.
- Windows 200% integer scaling keeps Skiko's default renderer; only fractional
  scaling selects OpenGL.
- An empty or whitespace-only compiled TMDB key is treated as missing, and
  `TmdbClient` no longer falls back silently if its configured HTTP client
  cannot be built.
- Collection load failures now show an error with retry instead of an empty
  state, and search pagination stays bound to the query that produced its
  results. Future-dated collection entries are labelled Upcoming and no longer
  block completion or inflate the missing-to-bucket-list count.
- Temporary database copies and update downloads are written safely and cleaned
  up; update asset naming is validated and downloads are renamed into place only
  after their checksum verifies.
- Android state survives rotation/config changes, Add uses IME padding, and the
  WAL-mode database is explicitly excluded from Auto Backup/device transfer in
  favor of Export/Import.
- Local-time input explains DST gaps, overlaps resolve to the earlier instant,
  and Stats period bounds stay fresh while the screen remains open.
- A single unparseable viewing no longer makes the whole library unopenable: the
  snapshot skips it, reports the count, and leaves the data available for
  export.
