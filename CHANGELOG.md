# Changelog

All notable changes to FilmLogger are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

Until the first release tag is created, changes stay under **Unreleased**. When
tagging, rename that heading to the release version and add the date, for
example `## [0.1.0] - 2026-11-15`.

## [Unreleased]

### Added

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
- Native desktop database import/export dialogs and backup-based export/import.
- CI for the Rust core, desktop UI, and Android APK on Windows x64/ARM64,
  Linux x64/ARM64, and macOS, plus tagged-release installer builds for Windows
  and Linux on x86_64 and ARM64 and a signed Android release APK.
- Linux AppImages are built on Ubuntu 22.04 (glibc 2.35), so they run on the
  oldest supported LTS and newer distributions rather than requiring a recent
  glibc.
- Automatic update checks on launch, plus manual “Check for Updates” buttons
  on desktop and Android. Releases publish Tauri updater signatures and
  `latest.json`; Android downloads the release APK and opens the installer.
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

### Changed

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
- Desktop database and TMDB commands now all run on Tauri's blocking pool, so a
  list reload, export, or import no longer freezes the window.
- Reading one viewing or one film page no longer loads the whole library, and
  the Stats tab aggregates without hydrating logs, so large databases open
  faster.
- The film-library payload carries only the fields the Films tab and collection
  cards render; full metadata loads with a film page.
- Android now takes its format keys and film keys from the Rust core instead of
  its own tables, so a core key change cannot leave the app behind.
- Android toolchain upgraded to Gradle 9.9.1 and AGP 9.5.1, with AGP's built-in
  Kotlin (2.2.10) replacing the `kotlin-android` plugin; `lintDebug` now passes,
  with uniffi's generated cleaner exempted from the reflection-blind `NewApi`
  check.
- Stats tab: dropped the first/last-watched line, the most-watched-films table,
  and the auditorium breakdown; ratings now show liked/disliked only as a pie
  chart, projection family is a pie chart, year/month/weekday share one
  switchable view (months labelled `June 2020`), and hourly viewings became four
  time-of-day quadrants from midnight. Total runtime stays on the page.
- The core `Stats` payload drops the now-unused fields (`first_viewed_at`,
  `last_viewed_at`, `top_films`, `viewings_by_screen`, `ratings.unrated`) and
  returns months oldest first as labelled rows.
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

### Removed

- Film tags from the UI, Rust API, FFI surface, and database schema.
- The duplicate in-content back link on Android's film screen; the app bar's
  back arrow is the single back affordance.

### Fixed

- Invalid database imports no longer replace the live database.
- Exporting over the live database path is rejected instead of deleting it.
- Deleting a viewing correctly recounts the remaining viewings as rewatches or
  first viewings.
- Format summaries and legality checks no longer drift between desktop and
  Android because both consume the Rust catalog.
- Legacy logs with custom formats and legacy metadata remain readable.
