# AGENTS.md

The agent-facing operating guide for this repository. `README.md` is the
human-facing quickstart, is curated by the maintainer, and intentionally omits
implementation detail; do not rewrite it unless explicitly asked. This file is
authoritative for agents. Update it whenever commands, invariants, or
cross-platform contracts change.

## Products and layout

| Product | Location | Identifiers |
|---|---|---|
| Core library | `crates/filmlogger-rs` | Rust package `filmlogger-rs`, lib `filmlogger_rs` |
| Core FFI bridge | `crates/filmlogger-ffi` | Rust package `filmlogger-rs-ffi`, lib `filmlogger_rs_ffi`; uniffi surface shared by Android, desktop, and the future Swift client |
| Compose client | `apps/client` | Gradle root; `shared` (KMP), `androidApp`, `desktopApp`; Android application id `ca.jakelandau.filmlogger` |
| Swift foundations | `apps/swift-client` | Swift package `FilmLoggerKit` over the generated UniFFI `FilmLoggerFFI` bindings; no SwiftUI app target yet |

Workspace facts: resolver 3, Rust edition 2024, MSRV 1.89, license
AGPL-3.0-or-later, workspace lints `unsafe_code = "warn"` and
`clippy::pedantic = "warn"`. The Cargo workspace has two members
(`crates/filmlogger-rs`, `crates/filmlogger-ffi`), so `cargo test --workspace`
covers the core and the uniffi cdylib. Date/time handling uses **Jiff**
(`jiff::Timestamp` for UTC instants and `jiff::ZonedDateTime` for local wall
time); `chrono` is not a dependency.

Client toolchain: Gradle 9.9.4, AGP 9.5.3, Kotlin 2.5.0, Compose Multiplatform
1.13.0, JDK 25 LTS, compileSdk 37.1, minSdk 26, targetSdk 37, arm64-v8a only,
uniffi 0.33, JNA 5.19.1. CI uses Eclipse Temurin 25 on x64/Linux and Microsoft
Build of OpenJDK 25 on Windows ARM64. `shared` targets Android plus a `desktop`
JVM; the UI, uniffi bindings, Coil 3, and platform seams live in `jvmCommonMain`,
with `actual`s in `androidMain` and `desktopMain`. The uniffi bindings are
generated from the host cdylib into `shared/build/generated/uniffi`
(gitignored). Compose Multiplatform 1.13.0 and Coil 3.7.0 move together: Coil
3.7 requires the Compose 1.13 dependency line. Compose
runtime/foundation/ui/material3 are declared explicitly in the version catalog,
and icons are bundled `ImageVector`s in `AppIcons.kt` rather than the deprecated
Material Icons Extended artifact.

Swift foundations: `apps/swift-client` is a platform-neutral Swift package used
to keep the Rust/UniFFI surface Apple-compatible before a SwiftUI client exists.
`FilmLoggerKit` wraps the blocking `Logger` facade on a private serial queue;
`Sources/FilmLoggerFFI` and `Sources/filmlogger_rs_ffiFFI/include` are
gitignored build output produced by `apps/swift-client/scripts/generate-bindings.sh`
(UniFFI `-l swift`). `scripts/test.sh` generates them and runs `swift test` on
macOS, linking the host debug `libfilmlogger_rs_ffi.dylib`. Do not hand-edit
generated Swift bindings. A future client must select its own Application
Support database path (the filename stays `watch_log.db` for portable copies)
and call the core off the main actor; the package wrapper already enforces the
serial background boundary.

Native storage: Android opens `<filesDir>/film_logger.db`; desktop opens
`%APPDATA%\ca.jakelandau.filmlogger\watch_log.db` on Windows or
`$XDG_CONFIG_HOME/ca.jakelandau.filmlogger/watch_log.db` elsewhere. These
filenames are stable user data.

Release runbook: `docs/RELEASING.md`.

## Where behavior lives

Core library (`crates/filmlogger-rs/src`):

- `domain.rs` — IDs, formats, legality, validation, serde.
- `catalog.rs` — `format_catalog()`, shared by the Compose client, the Swift
  foundations, and the future SwiftUI client through the FFI.
- `store.rs` — schema/migrations, derived projections, stats, import/export,
  corrupt-row-tolerant snapshot reads.
- `service.rs` — `FilmLogger` facade and the single-lock `LibrarySnapshot` used
  by client refresh.
- `tmdb.rs` — blocking TMDB client.
- `error.rs` — `thiserror` variants.

FFI bridge (`crates/filmlogger-ffi/src`): `{lib,types,convert}.rs` hold the
uniffi surface, DTOs, and conversions. Generated Kotlin bindings land in
`apps/client/shared/build/generated/uniffi/` and are consumed by `shared`;
generated Swift bindings land in `apps/swift-client/Sources/FilmLoggerFFI/`
and `apps/swift-client/Sources/filmlogger_rs_ffiFFI/include/` (all gitignored
build output). Both clients call the `FilmLogger` facade through UniFFI;
`Store` is public mainly for tests and tools, not a second app-facing API.

Compose client:
- `shared/src/jvmCommonMain/kotlin/ca/jakelandau/filmlogger/ui/` — `MainScreen`,
  one file per screen (Logs, Films, film page, Add, Edit, Stats, Settings),
  format picker/cards, cert resolvers, `TimeUtils`, `StatsTime`, `LogFilters`,
  `FilmSections`, `GitHubUpdater`, and the responsive shell.
- `shared/src/jvmCommonMain/kotlin/ca/jakelandau/filmlogger/App.kt` — Material
  theme, Coil singleton, `MainScreen`.
- Responsive layout: below 600 dp (`CompactWidth`) the shell uses the bottom
  navigation and the Logs and Films lists stay single-column; at 600 dp and
  wider it uses the navigation rail and those lists lay out two cards per row
  (section headers and empty states span the full width). Log cards and
  collections use a staggered two-column layout so varying card heights do not
  leave gaps between rows; the Films seen/bucket lists stay on a fixed grid.
- `shared/src/jvmCommonMain/Platform.kt` — `platform()` seam: database/cache
  paths, bundled-asset streams, and URL opening.
- Other seams: `PlatformBackHandler`, `DateTimePickerButton`,
  `rememberDatabaseFilePicker`, `updateInstaller`, `verifyEd25519`, and
  `assetUrl`; actuals live in `androidMain`/`desktopMain`. Desktop verifies
  update signatures with Bouncy Castle; Android does not ship Bouncy Castle and
  relies on Android's APK signing verification after the browser handoff.
- Shared UI state: `UiSavers.kt` holds saveable state for log filters and
  Stats period; `MainScreen` keeps a saveable-state holder per tab and a
  collection cache in memory, cleared on database import. `EditView` does not
  edit TMDB-owned titles; Add/Edit support notes, shown on log cards and film
  history. `FormatPicker` includes the catalog's Custom escape hatch with text
  fields for custom technology, auditorium, and medium ids.
- `shared/src/jvmCommonMain/resources/assets/` — cert icons, flags, not-rated
  placeholder, and TMDB logo, extracted through `assetUrl` into a versioned
  cache directory. Resolved file URLs are memoized; extraction is atomic and
  stale version directories are pruned only after 30 days so a concurrently
  running older install is not disturbed. The per-file asset provenance
  manifest is
  `shared/src/jvmCommonMain/resources/assets/cert-icons/ATTRIBUTION.md`.
- `androidApp` — `MainActivity`, manifest, launcher resources, signing config.
- `desktopApp` — JVM entry point, jpackage app-image config,
  `installer/filmlogger.iss` (Inno Setup Windows installer for x64 and ARM64),
  `icons/filmlogger.ico`, and the Linux/window icon PNGs under
  `src/main/resources/icons/`; `Main.kt` also writes the desktop rendering
  diagnostics and applies the optional Skiko renderer override.
- `packaging/flatpak/` — Flatpak manifest (`ca.jakelandau.filmlogger.yml`),
  desktop entry, AppStream metainfo template, launcher, and `.flatpakref` /
  `.flatpakrepo` templates. `scripts/flatpak/` builds signed bundles, merges
  architecture commits into the Pages repository snapshot, verifies the public
  repository, and runs the local install/update smoke test, including stable
  publication that advances beta and emits the stable descriptor.

Linux desktop distribution is Flatpak only. The app id is
`ca.jakelandau.filmlogger`; `stable` and `beta` are Flatpak branches of the
same signed OSTree repository at
`https://jakelandau.github.io/filmlogger-rs/flatpak/repo/`. GitHub Releases
carry per-tag offline `.flatpak` bundles, descriptors, checksums, and the
signature; automatic updates come from the repository published to the
`flatpak-pages` branch and served by GitHub Pages. Pages keeps only the current
branch tips (force-pushed orphan snapshots), so the site stays under the Pages
size budget; release assets archive the bundles. Flatpak bundles use a
dedicated OpenPGP key, separate from the Ed25519 update-signing key: the public
half is `packaging/flatpak/filmlogger.gpg`, and the private half is the
`FLATPAK_GPG_PRIVATE_KEY` Actions secret plus the maintainer's offline copy.
Never reuse, regenerate, or rotate that key casually: installed remotes trust
it. Normal Flatpak installs use `filmlogger-stable.flatpakref` or
`filmlogger-beta.flatpakref`; installing a `.flatpak` bundle does not configure
updates. The repository URL is part of the installed remote and must remain
stable or be redirected if Pages moves to a custom domain.

Swift foundations (`apps/swift-client`):
- `Sources/FilmLoggerKit/FilmLoggerClient.swift` — serial-queue wrapper around
  the blocking `Logger` facade; future SwiftUI code must go through this
  boundary rather than calling generated `Logger` methods on the main actor.
- `Sources/FilmLoggerKit/FormatCatalog+Home.swift` — catalog grouping and
  format-badge helpers over the generated FFI types.
- Generated `FilmLoggerFFI` and `filmlogger_rs_ffiFFI` targets under
  `Sources/` (gitignored build output).
- `scripts/generate-bindings.sh` (UniFFI `-l swift`), `scripts/test.sh` (macOS
  `swift test` linked against the host debug dylib), and XCTest coverage in
  `Tests/FilmLoggerKitTests/`.

Apps call the `FilmLogger` facade. `Store` is public mainly for tests and tools;
it is not a second app-facing API.

## Non-negotiable invariants

1. The Rust core is the source of truth for the domain model, format legality,
   validation, persistence, aggregate statistics, and TMDB access. Do not
   reimplement those rules in Kotlin. Presentation-only filtering and sorting
   may live in the UI, but must match across platforms.
2. Desktop and Android parity: the same content, actions, strings, and computed
   values on every screen; only native chrome, widget type, and layout differ.
   Any user-visible change updates both targets and the shared test suite.
3. Exception to (1): weekday and time-of-day stats are computed client-side in
   each log's own time zone because the core aggregates the other dimensions in
   UTC. `apps/client/shared/src/jvmCommonMain/.../ui/StatsTime.kt` implements
   Monday-first weekdays, four time-of-day quadrants (`00:00–06:00`,
   `06:00–12:00`, `12:00–18:00`, `18:00–24:00`) with all seven/four buckets
   always returned (zero buckets included so patterns stay visible), unknown
   time zone falls back to the device zone, and invalid or missing timestamps
   are skipped. Change it with `jvmCommonTest/.../StatsTimeTest.kt`; period
   log filtering and chart-shaping helpers live in `StatsLogic.kt` with
   `StatsLogicTest.kt`. Core month stats are also UTC: `Stats::viewings_by_month`
   aggregates across all years, January-first `MonthViewings` whose `month` is
   the display label (for example `June`); clients render the returned order
   directly. Core `Stats::films_by_certification` counts distinct seen films for
   `Settings.selected_board`, with `"Not rated"` for films without that board's
   certification. Scoped stats go through `FilmLogger::stats_for(StatsScope)`
   (FFI `statsFor`): rewatch classification always uses a film's full history,
   while other counts and film-level rankings use viewings in the range.
   `rewatched_films` and `top_rewatched_films` count films with repeat viewings
   in the range, ranked by repeat-viewing count. The core also owns rating
   `unrated` counts, runtime/genre/release-year coverage counts, and release
   decades; the client must not recompute scoped aggregates itself.
4. Every watch log has a valid format. `WatchLog::validate()` requires a format
   and a matching venue; `Format::validate()` enforces projection/screen/flag
   and home-medium/flag legality (`ProjectionScreenMismatch`, `FlagMismatch`,
   `HomeFlagMismatch`, `VenueFormatMismatch`, `MissingFormat`). Never bypass
   validation, default a missing format, or hand-write store rows.
5. Film identity: `FilmId::Imdb` when TMDB supplies an IMDB id, otherwise
   `FilmId::Tmdb`; the canonical key is `tt…` or `tmdb:<n>` via `FilmId::key()`,
   parsed with `FilmId::from_key()`. The uniffi DTO mirrors `FilmId` as an enum
   (`Imdb { id }` / `Tmdb { id }`), and the FFI crate exports
   `film_id_from_key` / `film_key_of` (Kotlin `filmIdFromKey` / `filmKeyOf`) so
   the client never parses or formats the key itself. Never use a raw TMDB id as
   the canonical key when an IMDB id exists.
6. Time: `watched_at` is a UTC instant (`jiff::Timestamp`); constructors take
   device-local wall time (`jiff::ZonedDateTime`) and convert with `.timestamp()`.
   `NewLogDetails.watched_at` and FFI timestamp strings are RFC 3339 UTC;
   `timezone` stores the IANA zone the time was entered in. Stored JSON keeps
   the chrono-era RFC 3339 string shape, with a literal legacy-fixture test.
   Display and input conversion live in `.../ui/TimeUtils.kt` and use the log
   zone with device fallback; the compact log stamp appends the stored zone id
   only when it differs from the device zone. Keep `TimeUtilsTest.kt` in step.
   Core year/month stats are UTC; weekday and the four time-of-day quadrants
   are zone-aware in the client via `StatsTime.kt`.
7. Store-derived fields: `rewatch` (true when the viewing is not the film's
   first by `watched_at`, then row id), `watch_count` (all viewings including
   this one), and `format_summary` are maintained by `Store::insert`,
   `Store::update`, and `Store::hydrate`. Supplied values are ignored; clients
   treat them as read-only.
8. User state is separate from TMDB metadata: `favorite`, `watchlisted`, and
   `created_at` are preserved by `upsert_film`; `refresh_film` preserves the
   existing canonical `FilmId` so logs stay attached. Change user state only
   through `set_favorite` / `set_watchlisted`.
9. Schema discipline: `SCHEMA_VERSION` is currently 3 in `store.rs`. Any schema
   change bumps it, adds a migration arm for every prior version, and adds a
   migration test using a versioned fixture in `tests/store.rs` (v1 and v2
   migrations are already covered). Never edit a shipped migration.
   `Store::open` rejects newer schemas with `SchemaTooNew`. Before migrating an
   older schema it writes a consistent backup beside the database via SQLite's
   backup API (`<db>.bak-v<old>-<timestamp>`, owner-only on Unix), keeps the
   three newest backups, and reports the backup path in `MigrationFailed` if the
   migration errors; keep that coverage in `tests/store.rs`. Every migration
   runs in a transaction and stamps `user_version` atomically (the v2->v3 drop
   is idempotent if the column is already gone). Export uses SQLite's backup
   API. Import first copies the source via SQLite backup into an in-memory store,
   migrates and validates it there (schema queries, `integrity_check`,
   `foreign_key_check`, settings, all films, all logs deserialized and
   validated, stats), and only then backs it over the live connection; a bad
   import never touches live data. Export and import reject the live database
   and its `-wal`/`-shm`/`-journal` companion files. Do not replace these with
   file copies, and do not remove the
   `#[serde(default)]` compatibility fields from stored JSON documents.
10. TMDB credentials are compile-time only: `build.rs` reads `TMDB_API_KEY`,
    re-emits it with `cargo:rustc-env`, and
    `COMPILED_API_KEY = option_env!("TMDB_API_KEY")` embeds it. A key starting
    with `eyJ` (v4 Read Access Token) is sent as `Bearer`; anything else is sent
    as `?api_key=`. A missing, empty, or whitespace-only key yields
    `NoCompiledApiKey` at `FilmLogger::open`. Never read the key from the
    runtime environment, print it, or commit it. `TmdbClient` does not silently
    fall back to a default HTTP client if its configured client fails to build;
    the failure surfaces as a sanitized network error. IMDB ids are
    percent-encoded as one path segment. Tests use wiremock and
    `TmdbClient::with_base_url`; only the live smoke hits `api.themoviedb.org`.
11. The TMDB client is blocking `reqwest`, and SQLite calls are synchronous.
    The Compose client calls the facade and the updater with
    `withContext(Dispatchers.IO)`. Never call them from a UI or main thread.
12. Wire contract: the uniffi DTOs in `crates/filmlogger-ffi/src/types.rs` are
    the source of truth for the client. Adding, removing, or renaming a field
    requires updating the Rust DTOs/conversions, the shared UI/tests, and the
    regenerated bindings. Unit enum variants serialize as strings;
    `Custom(String)` serializes as `{"custom": "..."}`. `FilmListEntry.film` is
    the slim `LibraryFilm` projection (the eight fields the Films tab and
    collection cards render); `FilmMetadata` is the full metadata path used by
    a film page. The FFI crate owns the format-key mapping
    (`format_parts` / `format_from_parts`) and the short log-card category label
    (`format_badge`) that the picker and cards drive, so Kotlin never
    hard-codes a catalog key. Home-medium selection groups
    (`FormatCatalog::medium_groups`, `HomeMediumOption::group`) and the Stats
    `viewings_by_home_group` totals also come from the core catalog; custom
    media group as `other`. The picker appends a Custom option with text fields
    for custom technology/auditorium/medium ids (blank ids default to
    `"Custom"` in the UI). Client refresh uses `Logger.snapshot()` /
    `AppSnapshot`, one locked FFI call returning logs, films, all-time stats,
    settings, rating boards, and `skipped_logs`; do not split the refresh back
    into separate calls. A single unparseable log row is skipped in the
    snapshot (counted in `skipped_logs` and surfaced by the UI) while the rest
    of the library stays usable; `Store::list()` remains strict for callers
    that need every row. Migration/backup failures use
    `LoggerError::Migration { detail }` so the client can show the backup path.
    FFI count conversions saturate consistently, and a poisoned logger mutex
    maps to a normal error instead of panicking across the boundary.
13. Generated bindings are build output, not source:
    `apps/client/shared/build/generated/uniffi/` is gitignored and produced by
    the `generateUniffiBindings` Gradle task (host debug cdylib plus the
    `bindgen` example). Swift bindings under
    `apps/swift-client/Sources/FilmLoggerFFI/*.swift` and
    `Sources/filmlogger_rs_ffiFFI/include/*.h` are likewise gitignored and
    produced by `apps/swift-client/scripts/generate-bindings.sh`. Never
    hand-edit or commit generated bindings; an FFI surface change regenerates
    and tests both Kotlin and Swift bindings. A new FFI method must be exported
    in `lib.rs` and imported from `uniffi.filmlogger_rs_ffi` in Kotlin. Kotlin
    imports reference the `filmlogger_rs_ffi` native library name, so the
    crate's `[lib] name` and the `--crate` argument in the client build must
    stay in step.
14. Rating boards: `RATING_BOARDS` / `rating_boards()` in `domain.rs` is the
    shared list; `Settings.selected_board` stores a region code (default `US`),
    and legacy `mpa` / `bbfc` / `fsk` keys normalize through
    `normalize_board_key`. Do not hard-code board lists in the client. Official
    certification symbols live in
    `apps/client/shared/src/jvmCommonMain/resources/assets/cert-icons/{official,flags}`,
    with the symbol map in `OfficialIcons.kt` and the resolver in
    `CertificationIcons.kt`; add or change a symbol in those two files. A film
    with no certification for the selected board renders the generated
    `cert-icons/not_rated.svg` placeholder (dashed NR, announced as "Not
    rated"); it is not board artwork and has no map entry.
15. License and credits: AGPL-3.0-or-later. `THIRD_PARTY.md` is the dependency,
    shipped-runtime, bundled-asset, and build-tool inventory; it records direct
    dependencies plus materially shipped transitive/runtime components, with
    build-only tools in a separate section. Every dependency, version, or
    shipped-component change updates `THIRD_PARTY.md` and the Settings credits
    in `.../ui/Credits.kt` together. New dependencies must be AGPL-compatible,
    and `Cargo.lock` pins Rust transitive crates while the Gradle version
    catalog pins direct client library/plugin versions (there is no Gradle
    dependency locking/verification).
16. TMDB transport failures are sanitized: `Error::Http` carries only an
    `HttpFailure` class, never the `reqwest::Error` (its display includes the
    request URL and a v3 `api_key`). Clients render `Throwable.userMessage`, not
    raw exception details; the FFI also redacts any `api_key=` it sees.
17. Desktop file pickers use Swing `JFileChooser`, never AWT `FileDialog`, which
    has crashed the JVM inside Compose. Show the modal dialog off the Compose
    dispatcher (`withContext(Dispatchers.IO)` plus `SwingUtilities.invokeLater`
    and a latch); blocking a Compose coroutine's dispatcher with `invokeAndWait`
    makes Compose throw its fatal-coroutine exception and closes the app.
    Database import/export must not take the process down. Uncaught exceptions
    are appended to `<cache>/desktop-crash.log`.
18. Bundled Compose assets are served to Coil as `file:///…` URLs. Add
    `"file://" + file.toURI().rawPath`, not `file.toURI().toString()`, which is
    `file:/C:/…` and matches no Coil fetcher, so the image silently stays blank
    (cert icons, flags, the TMDB logo). Extraction is per `APP_VERSION` under
    `<cache>/assets/<version>/` so a rebuilt asset replaces the copy an older
    build extracted. Resolved asset URLs are memoized in memory; extraction
    writes a temporary file and renames it into place, and stale version
    directories are pruned only after 30 days. Do not reintroduce per-call
    filesystem checks during composition or delete another version's directory
    immediately. Bundled SVGs must not style elements through CSS
    `<style>` classes: Skia ignores class rules (desktop renders those paths
    black); use presentation attributes such as `fill="#fff"`. `AssetSvgTest`
    decodes the real assets and checks the TMDB gradient and class-coloured
    icons.
19. Desktop icons: Windows uses `desktopApp/icons/filmlogger.ico` unchanged;
    Linux uses the white-plated `src/main/resources/icons/filmlogger-linux.png`
    so the black reel stays visible on dark panels. Both are wired through
    `iconFile` and the runtime `Window(icon = …)`. Android keeps its adaptive
    icon with the white background layer.
20. Apple/Swift compatibility gate: keep the macOS Rust CI row permanently even
    though no Apple client ships yet. It runs host Rust tests, `cargo check -p
    filmlogger-rs-ffi` for `aarch64-apple-ios` and `aarch64-apple-ios-sim`, and
    the Swift package smoke test.
21. `apps/swift-client` is foundations only; there is no SwiftUI app target
    yet. Future SwiftUI work must follow the same content and computed-value
    parity contract as desktop and Android.
22. Swift blocking boundary: blocking facade calls run off the main actor and
    cooperative pool via the package's private serial `DispatchQueue`. Do not
    call generated `Logger` directly from UI or main-actor code.
23. Windows installers: both x64 and ARM64 are shipped as Inno Setup `.exe`
    installers (`filmlogger-<tag>-windows-{x64,arm64}.exe`) built from the
    jpackage app-image by `:desktopApp:packageWindowsInstaller`. Windows ARM64
    builds natively on `windows-11-arm` with Microsoft Build of OpenJDK 25
    (JNA 5.19.1, Skiko runtime-all, and the Rust core all include ARM64
    binaries); x64/Linux use Eclipse Temurin 25. Do not add a second
    jpackage/WiX MSI path: JDK-8361207 native ARM64 MSI support is only in
    OpenJDK master (JDK 29 development) and is not in a GA JDK yet. Prerelease
    builds before this transition used MSI; their updater looks for `.msi`
    assets, so those test installs require a one-time manual uninstall/reinstall
    to move to the Inno Setup installer.
24. Asset provenance: record source page, author, and license for every asset
    added under
    `apps/client/shared/src/jvmCommonMain/resources/assets/cert-icons/` in its
    `ATTRIBUTION.md` manifest; `AssetAttributionTest` checks every SVG is
    represented. Official rating symbols come from Wikimedia Commons (plus
    `my_u.svg` from English Wikipedia) with per-file metadata in the manifest;
    the country/region flags under `flags/` come
    from `HatScripts/circle-flags` under MIT (license text in
    `cert-icons/CIRCLE_FLAGS_LICENSE.md`); `cert-icons/not_rated.svg` is
    project-authored AGPL artwork; and the TMDB logo keeps its attribution in
    `Credits.kt` (`TMDB_ATTRIBUTION`).

## Commands and verification

| Task | Command | Working directory |
|---|---|---|
| Rust tests | `cargo test --workspace` | repo root |
| Rust MSRV check | `cargo +1.89.0 check --workspace --all-targets` | repo root |
| Rust lint | `cargo clippy --workspace --all-targets -- -D warnings` | repo root |
| Rust format | `cargo fmt --all -- --check` | repo root |
| Rust security audit | `cargo audit` (uses `.cargo/audit.toml`) | repo root |
| Dependency reports | `bash scripts/generate-dependency-reports.sh` | repo root |
| Client shared tests | `bash ./gradlew :shared:desktopTest :desktopApp:test` | `apps/client` |
| Client desktop run | `bash ./gradlew :desktopApp:run` | `apps/client` |
| Client Windows app-image | `bash ./gradlew :desktopApp:createDistributable -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY"` | `apps/client` |
| Client Windows installer | `bash ./gradlew :desktopApp:packageWindowsInstaller -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY"` | `apps/client` |
| Client Linux app image | `bash ./gradlew :desktopApp:createDistributable -PappVersion=0.1.0 -PtmdbApiKey="$TMDB_API_KEY"` | `apps/client`, on Linux |
| Linux Flatpak bundle | `scripts/flatpak/build.sh --version 0.1.0 --date YYYY-MM-DD --arch x86_64 --branch beta --app-image apps/client/desktopApp/build/compose/binaries/main/app/FilmLogger --work build/flatpak --repo flatpak-out/repo --bundle flatpak-out/filmlogger-linux-x86_64.flatpak` | repo root, Linux with signing env |
| Flatpak install/update smoke | `scripts/flatpak/smoke-test.sh --repo flatpak-out/repo --bundle flatpak-out/filmlogger-linux-x86_64.flatpak --version 0.1.0 --work build/flatpak-smoke` | repo root, disposable user |
| Android debug APK | `bash ./gradlew :androidApp:assembleDebug -PtmdbApiKey="$TMDB_API_KEY" -PcargoBin="$(command -v cargo)" -PndkRoot="$ANDROID_NDK_HOME"` | `apps/client` |
| Android lint/release check | `bash ./gradlew :androidApp:lintDebug :androidApp:lintRelease :androidApp:compileReleaseKotlin -PtmdbApiKey="$TMDB_API_KEY" -PcargoBin="$(command -v cargo)" -PndkRoot="$ANDROID_NDK_HOME"` | `apps/client` |
| Android release APK | `bash ./gradlew :androidApp:assembleRelease -PrequireReleaseSigning=true -PappVersion=0.1.0 -PappVersionCode=1 -PtmdbApiKey="$TMDB_API_KEY" -PcargoBin="$(command -v cargo)" -PndkRoot="$ANDROID_NDK_HOME"` | `apps/client` |
| Live TMDB smoke | `cargo run -p filmlogger-rs --example tmdb_smoke` | repo root |
| Regenerate bindings | `bash ./gradlew generateUniffiBindings -PcargoBin="$(command -v cargo)"` | `apps/client` |
| Generate Swift bindings | `bash apps/swift-client/scripts/generate-bindings.sh` | repo root |
| Swift package smoke (macOS) | `bash apps/swift-client/scripts/test.sh` | repo root |

Focused checks: `cargo test -p filmlogger-rs <filter>` (or `--test store` for
one integration file); `bash ./gradlew :shared:desktopTest --tests
"ca.jakelandau.filmlogger.ui.<Class>"`; and
`bash ./gradlew :androidApp:assembleDebug` with the same `-P` flags as the
table.

Manual binding-generation fallback (repo root), when Gradle cannot run:

```sh
cargo build -p filmlogger-rs-ffi
cargo run -p filmlogger-rs-ffi --example bindgen -- generate \
  -l kotlin --crate filmlogger_rs_ffi \
  --out-dir apps/client/shared/build/generated/uniffi \
  target/debug/filmlogger_rs_ffi.dll
```

Use `target/debug/libfilmlogger_rs_ffi.so` on Linux or `.dylib` on macOS.

Notes:

- `cargo test` needs no TMDB key; only the live smoke does. The key is embedded
  at compile time, so changing it requires a rebuild (`rerun-if-env-changed`).
- PowerShell: `$env:TMDB_API_KEY = "..."`; bash/zsh: `export TMDB_API_KEY="..."`.
- Gradle daemons hide the shell environment, so pass the key as
  `-PtmdbApiKey`. An empty value builds a keyless cdylib that fails at
  `Logger.open` with `NoCompiledApiKey`.
- Gradle resolves Maven Central coordinates through Google's GCS mirror before
  Central (`apps/client/settings.gradle.kts`). `repo.maven.apache.org` returns
  HTTP 429 to shared GitHub runner egress IPs and Gradle does not retry 429s;
  the mirror is listed in Maven Central's own repository metadata. Keep
  `mavenCentral()` last as the fallback for artifacts the mirror has not
  ingested yet (it can lag by about a day).
- `gradlew` is committed without the execute bit; invoke it as
  `bash ./gradlew`. On Windows workstations where `bash` resolves to WSL, run
  `cmd /c "gradlew.bat <tasks> -PcargoBin=... -PndkRoot=..."` with `JAVA_HOME`
  set to a full JDK 25 install.
- Set `ANDROID_NDK_HOME` / `ANDROID_NDK_LATEST_HOME` or pass `-PndkRoot`.
  There is no machine-specific NDK fallback; the Android `buildArmCdylib` task
  fails with a clear message when none is configured. The native library is
  copied into `androidApp/build/generated/jniLibs` (not the source tree).
  Install `cargo-ndk` and add the `aarch64-linux-android` Rust target. The
  Android build produces a host debug cdylib for bindgen and a release
  `aarch64-linux-android` cdylib for the APK.
- Android release signing reads `ANDROID_KEYSTORE_PATH` /
  `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD`, or
  `~/.filmlogger/release-signing.properties`. Pass
  `-PrequireReleaseSigning=true` (release workflow does) to make packaging tasks
  fail before producing an unsigned APK. The package id and signing key must
  stay unchanged so in-place updates preserve `film_logger.db`. Android Auto
  Backup and device transfer exclude the WAL-mode database files
  (`res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`); database
  movement uses explicit Export/Import, which use SQLite's consistent backup.
- The A54 (`RZCW81D02XA`) is the compact-width device. Install with
  `adb install -r apps/client/androidApp/build/outputs/apk/debug/androidApp-debug.apk`;
  never uninstall or clear its data. `uiautomator dump` verifies Compose text.
- Desktop packaging uses the release host cdylib and includes
  `jdk.accessibility` for Windows screen readers. The packaged app loads the
  cdylib from `app/resources/native`; dev runs use `target/debug` via Gradle.
  The Flatpak manifest consumes the same jpackage app image (including its
  bundled JDK runtime and cdylib), targets
  `org.freedesktop.Platform//25.08`/`org.freedesktop.Sdk//25.08`, and installs
  the launcher, desktop entry, metainfo, and icon under `/app`. Its sandbox has
  network, X11, IPC, DRI, and only the XDG Documents/Downloads directories plus
  created `~/Documents` and `~/Downloads` fallbacks for the non-portal Swing
  file chooser (so it works with localized XDG names and without xdg-user-dirs
  configured). The desktop entry sets `StartupWMClass` to the jpackage launcher's
  WM class so desktop docks and taskbars associate the window with the
  `ca.jakelandau.filmlogger` icon. The database is app-local under
  `~/.var/app/ca.jakelandau.filmlogger/`; it does not share the old DEB/RPM
  `~/.config/ca.jakelandau.filmlogger/watch_log.db` path, so migration is via
  the old app's Export database and the Flatpak's Import database actions.
- Desktop packaging needs a full JDK 25 with `jpackage` and, on Windows, Inno
  Setup (`ISCC.exe`, detected from PATH/`Program Files` or pass `-Piscc=...`).
  The Android Studio JBR does not include `jpackage`. Use a full JDK 25 as
  `JAVA_HOME`; Android builds also work on JDK 25. Each launch appends one
  rendering line to
  `<cache>/ca.jakelandau.filmlogger/desktop-diagnostics.log`; set
  `render-api.txt` there (or `FILMLOGGER_RENDER_API`) to `OPENGL`, `DIRECT3D`, or
  `SOFTWARE` to test a Skiko renderer. Windows with fractional display scaling
  defaults to `OPENGL` because the Direct3D backend softens the client area at
  those scales; integer scaling keeps Skiko's default.
- CI (`.github/workflows/ci.yml`) runs Rust tests on Windows x64, Linux x64,
  and macOS; a Rust 1.89 MSRV check; `cargo audit` with `.cargo/audit.toml`;
  clippy/fmt/live smoke once on Linux; Compose client tests and Windows
  installers on Windows x64 and Windows ARM64, with Linux app-image packaging
  and tests on x64 and app-image packaging on ARM64; a Flatpak job on both
  architectures that builds a signed test Flatpak with a throwaway key and, on
  x64, runs the descriptor install, launch, pruned update, database
  persistence, and beta-to-stable publication smoke test; Android
  `lintDebug`/`lintRelease`, debug and unsigned
  release assembly on JDK 25; and an uploaded `dependency-reports` artifact
  from `scripts/generate-dependency-reports.sh`.
  The macOS row is the Apple compatibility gate: besides host tests it runs
  `cargo check` for `aarch64-apple-ios` and `aarch64-apple-ios-sim` and the
  Swift package smoke test, because macOS/iOS/iPadOS are future Swift-client
  targets even though no client ships yet. Flatpak jobs use Ubuntu 24.04 and
  the Freedesktop 25.08 runtime/SDK, so the runtime supplies the glibc and
  desktop libraries independently of the host distribution. Release CI first
  validates the tag (SemVer shape and reachability from `main`) and runs a
  `verify` job (`cargo fmt --check`, clippy, workspace tests, and Compose
  shared/desktop tests) before building Windows x64/ARM64 installers, signed
  Flatpak bundles and repository commits, and the signed APK. The release job
  merges the Flatpak builds into the signed Pages snapshot, verifies the public
  repository, then signs `SHA256SUMS` with Ed25519 before publishing the
  release. `gradle-wrapper.properties` pins the Gradle
  distribution SHA-256; keep it in step with any wrapper upgrade. Bouncy Castle
  is a desktop dependency (Ed25519 update verification); do not add it back to
  `jvmCommonMain` or the Android APK.
- `createDistributable` can stay UP-TO-DATE after a resource change; use
  `--rerun-tasks` when validating packaged resources. When packaging the same
  checkout on both Windows and Linux locally, delete `desktopApp/build` first:
  jpackage runtime images and the native resource directory are OS-specific.

### Testing conventions

Core unit tests live beside their modules; integration tests in
`crates/filmlogger-rs/tests` use wiremock, tempfile, and
`Store::open_in_memory`. Shared client logic is tested with `kotlin.test` in
`apps/client/shared/src/jvmCommonTest` and runs on the desktop JVM. The Swift
foundations are tested with XCTest in `apps/swift-client/Tests` on macOS; tests
that open a logger skip when the build has no compiled TMDB key. Do not add
live-network tests; the release/updater crypto tests use generated fixtures.

## Conventions and guardrails

Rust: public APIs get `///` docs, fallible public functions get `# Errors`,
expected failures return `Result` (add `thiserror` variants in `error.rs`), and
panics are reserved for impossible states. Keep `clippy::pedantic` clean; do not
silence lints without a narrow reason. Do not add `unsafe` code.

Keep domain serde shapes backward-compatible; additive fields use
`#[serde(default)]`. Renaming or removing a serialized field or enum tag
requires updating the FFI DTOs, the client, and handling existing stored
documents.

Kotlin: Compose Material 3; keep pure logic in testable top-level functions;
route Rust calls through `Dispatchers.IO`; keep Android and desktop copy
identical. The shared UI must not import `android.*`; use the platform seams.
There is no ktlint/detekt task configured.

Changelog: record notable user-visible changes under `## [Unreleased]` using
Keep a Changelog categories (`Added`, `Changed`, `Removed`, `Fixed`); do not
rewrite released sections.

Commits: follow the observed Conventional Commits style (`feat:`, `fix:`,
`refactor:`, `test:`, `style:`, `ci:`, `chore:` with optional scope); keep
mechanical renames separate from behavior changes.

Never commit secrets, keystores, signing properties, `.env`, or database files.
`.gitignore` covers them; local signing material lives outside the repo in
`~/.filmlogger/`.

Releases: agents may cut **prereleases only**. The tag text is the only switch:
any `-suffix` makes the `prepare` job set `prerelease=true`, which marks the
GitHub release as a prerelease and keeps it out of `/releases/latest`, so stable
clients never see it. Never push a stable tag (`v0.2.0`), create a release by
hand (`gh release create`/`gh release edit --prerelease=false`), or promote an
existing prerelease — stable cuts are human-only. Tags matching `v*` trigger
`.github/workflows/release.yml`. The prepare job validates the SemVer tag and
requires the tagged commit to be reachable from `main`; a verify job runs Rust
format, clippy, workspace tests, and Compose shared/desktop tests before the
package jobs start. It builds the Windows x64/ARM64 Inno Setup installers,
signed Linux x64/aarch64 Flatpak bundles and repository commits, and the signed
Android APK (passing `-PrequireReleaseSigning=true`). The release job merges
the Flatpak commits into a force-pushed orphan `flatpak-pages` snapshot,
verifies the public Pages repository, stages descriptors with the bundles, then
publishes `SHA256SUMS` and `SHA256SUMS.sig`. Versions come from the tag
(Windows installers keep the tag version in `AppVersion` while
`VersionInfoVersion` uses the numeric base;
Flatpak keeps the full tag version in its metainfo/build branch metadata);
Android uses the Actions run number as `versionCode`. A prerelease tag updates
only Flatpak's `beta` branch; a stable tag updates `stable` and advances `beta`
to the same content. GitHub Pages must be configured to deploy from the
`flatpak-pages` branch, and the Flatpak signing key secret must match the
checked-in public key, before the first release.

Updaters: the client reads the GitHub latest-release API from `GitHubUpdater.kt`
(`REPO = "jakelandau/filmlogger-rs"`). `UpdateInstaller.checkForUpdate` only
looks up the release and selects the host artifact; nothing is downloaded until
the user confirms in the "Update available" dialog (`Download update` /
`Not now`). Both the startup check and Settings > Check for Updates open that
dialog (Android shows it too). Only assets named `filmlogger-<tag>-…` are
considered, and the cache filename is validated as a bare safe filename.
Desktop downloads to a `.part` file, verifies the Ed25519 signature over
`SHA256SUMS` (desktop-scoped `verifyEd25519` actual) and the artifact SHA-256,
then atomically renames it into place before launching the
installer: Windows launches one elevated helper that waits for the client to
exit, runs the new Inno Setup installer silently (`/VERYSILENT
/SUPPRESSMSGBOXES /NORESTART /CLOSEAPPLICATIONS /LOG=<update.log>`), then finds
the installed executable through the uninstall registry (`InstallLocation`,
normalizing Inno Setup's trailing backslash) and relaunches it through
`explorer.exe` at the user's normal integrity level.
Linux desktop builds are Flatpak-only and always defer updates to Flatpak:
`updateInstaller().management` is `FLATPAK` on Linux, the startup check is
skipped, Settings shows Flatpak update guidance instead of the channel
picker/button, and neither `checkForUpdate` nor `installUpdate` downloads from
GitHub. The in-app channel setting applies only to Windows and Android.
Android opens the release APK URL in the
browser and the user installs it there; the app must not declare
`REQUEST_INSTALL_PACKAGES` or invoke the package installer itself, because
Play Protect treats sideloaded self-installing APKs as likely harmful.
Inno Setup keys
updates by a fixed AppId, so Windows updates replace the installed files
without an MSI uninstall-first step. The installer's postinstall `[Run]` entry
provides the checked-by-default "Launch FilmLogger" checkbox for interactive
installs; silent updates skip it and rely on the helper relaunch. `Settings.update_channel` selects
`stable` (the default) or `prerelease`: stable uses `/releases/latest`, while
prerelease reads the releases list and picks the highest semantic version.
Publish prerelease tags with the GitHub prerelease flag so stable clients never
see them. A repository rename or asset rename requires updating the updater and
the release workflow, plus the Android APK selection.

### Cutting a prerelease

Only the tag matters; there is no version file to bump and no manual release
step. Pushing the tag is the whole action, so get the commit right first.

1. Tag a commit that is already pushed to `main` and green in CI
   (`gh run list --workflow ci.yml -L 1`). The release workflow rejects tags
   that are not SemVer-shaped or whose commit is not reachable from `main`, but
   CI green on the exact commit is still required.
2. Continue the running series shown by `git tag --sort=-v:refname` — a new
   suffix, never a reused tag. The `v` prefix is required:
   `on.push.tags: ["v*"]` means an unprefixed tag runs nothing.

   ```sh
   git tag v0.1.0-rc.N   # N is the next unused suffix
   git push origin v0.1.0-rc.N
   gh run list --workflow release.yml -L 1   # then: gh run watch <run-id>
   gh release view v0.1.0-rc.N --json isPrerelease,assets
   ```
3. A failed run consumes its tag. Tag the next suffix instead of force-moving or
   deleting it, and never flip a published release's prerelease flag. Follow the
   stable release checklist in `docs/RELEASING.md` before cutting `v0.1.0`.
4. Leave `## [Unreleased]` in place for a prerelease; only a stable cut renames
   it to the version heading. The workflow supplies the release body with asset
   and upgrade notes; for a stable cut the maintainer updates the changelog and
   may curate the release notes on GitHub.
