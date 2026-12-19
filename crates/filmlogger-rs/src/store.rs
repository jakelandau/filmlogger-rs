//! SQLite-backed watch log store.
//!
//! Two tables hold the product's data: `films` carries one row per film
//! (TMDB metadata plus the user's own favorites/watchlist state) and
//! `watch_log` carries one JSON document per viewing, with a denormalized
//! `film_id` and `watched_at_ms` so rows can be filtered and ordered without
//! parsing every document.
//!
//! `rewatch` and `watch_count` are projections, not stored user data: they are
//! recomputed on every read from the film's viewings in chronological order
//! (`watched_at_ms`, then row id), so deleting a viewing corrects the rest.

use std::collections::{BTreeMap, HashMap, HashSet};
use std::path::{Path, PathBuf};
use std::time::Duration;

use jiff::{Timestamp, tz::TimeZone};
use rusqlite::backup::Backup;
use rusqlite::{Connection, OpenFlags, OptionalExtension, params};
use serde::Serialize;

use crate::catalog::home_medium_group_for_key;
use crate::domain::{
    Certifications, FilmId, FilmListEntry, FilmMetadata, Format, Genre, LibraryFilm, Rating,
    Settings, UpdateChannel, Venue, WatchLog,
};
use crate::error::Error;

/// The `settings` table row key for the [`Settings`] document.
const SETTINGS_KEY: &str = "settings";

/// English month labels used in statistics, January first.
const MONTH_NAMES: [&str; 12] = [
    "January",
    "February",
    "March",
    "April",
    "May",
    "June",
    "July",
    "August",
    "September",
    "October",
    "November",
    "December",
];

/// The schema version this build creates and understands.
const SCHEMA_VERSION: i64 = 3;

/// Number of pre-migration database backups kept alongside a file database.
const MAX_MIGRATION_BACKUPS: usize = 3;

/// The `films` columns, in [`RawFilmRow`] order.
const FILM_COLUMNS: &str = "film_id, tmdb_id, imdb_id, title, original_title, \
     release_date, release_year, runtime_minutes, overview, tagline, \
     original_language, poster_path, backdrop_path, vote_average, vote_count, \
     popularity, adult, genres, \"cast\", certifications, collection, \
     favorite, watchlisted, metadata_refreshed_at";

/// SQLite-backed watch log store.
#[derive(Debug)]
pub struct Store {
    conn: Connection,
}

impl Store {
    /// Open (or create) a store at `path`, migrating the schema if needed.
    ///
    /// Before upgrading an older schema, a consistent snapshot of the database
    /// is written beside it with a `.bak-v<old>-<timestamp>` suffix using
    /// SQLite's online backup API. The three newest migration backups are kept;
    /// older ones are pruned after a successful open. If migration fails, the
    /// returned error includes the backup path.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] if the database cannot be opened, a
    /// [`Error::MigrationBackupFailed`] error if the pre-migration snapshot
    /// cannot be written, [`Error::MigrationFailed`] if a migration fails, or
    /// [`Error::SchemaTooNew`] if the database's schema version is newer than
    /// this build understands.
    pub fn open(path: impl AsRef<Path>) -> Result<Self, Error> {
        let path = path.as_ref();
        let conn = Connection::open(path)?;
        configure(&conn)?;
        let store = Self { conn };
        let version: i64 = store
            .conn
            .query_row("PRAGMA user_version", [], |row| row.get(0))?;
        if version > 0 && version < SCHEMA_VERSION {
            let backup = store.backup_before_migration(path, version)?;
            if let Err(error) = store.migrate() {
                return Err(Error::MigrationFailed {
                    backup,
                    detail: error.to_string(),
                });
            }
        } else {
            store.migrate()?;
        }
        prune_migration_backups(path);
        Ok(store)
    }

    /// Snapshot an older-schema database before running migrations.
    fn backup_before_migration(&self, path: &Path, version: i64) -> Result<PathBuf, Error> {
        let backup_path = next_migration_backup_path(path, version);
        let result = (|| -> Result<(), Error> {
            let mut out = Connection::open(&backup_path)?;
            let backup = Backup::new(&self.conn, &mut out)?;
            backup.run_to_completion(100, Duration::from_millis(10), None)?;
            drop(backup);
            drop(out);
            #[cfg(unix)]
            set_private_file_permissions(&backup_path)?;
            Ok(())
        })();
        if let Err(error) = result {
            let detail = error.to_string();
            let _ = std::fs::remove_file(&backup_path);
            return Err(Error::MigrationBackupFailed {
                path: backup_path,
                detail,
            });
        }
        Ok(backup_path)
    }

    /// Open an in-memory store (for tests).
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] if the in-memory database cannot be
    /// opened or the schema cannot be created.
    pub fn open_in_memory() -> Result<Self, Error> {
        let conn = Connection::open_in_memory()?;
        configure(&conn)?;
        let store = Self { conn };
        store.migrate()?;
        Ok(store)
    }

    /// Insert a log, assigning its row id. Returns the stored log, hydrated
    /// from the `films` table with its derived fields.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a write failure, [`Error::Serde`] if the
    /// log cannot be serialized, or a validation error if the log is invalid.
    pub fn insert(&self, mut log: WatchLog) -> Result<WatchLog, Error> {
        log.id = 0;
        log.rewatch = false;
        log.watch_count = None;
        log.set_derived();
        log.validate()?;
        let watched_at_ms = log.watched_at.as_millisecond();
        let tx = self.conn.unchecked_transaction()?;
        insert_film_row(
            &tx,
            &FilmMetadata::from_log(&log),
            &Timestamp::now().to_string(),
            true,
        )?;
        tx.execute(
            "INSERT INTO watch_log (film_id, watched_at_ms, doc) VALUES (?1, ?2, ?3)",
            params![log.film_id.key(), watched_at_ms, String::new()],
        )?;
        log.id = tx.last_insert_rowid();
        let doc = serde_json::to_string(&log)?;
        tx.execute(
            "UPDATE watch_log SET doc = ?1 WHERE id = ?2",
            params![doc, log.id],
        )?;
        tx.commit()?;
        self.get(log.id)?.ok_or(Error::LogNotFound { id: log.id })
    }

    /// Get a log by its row id, if present.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a read failure, or [`Error::Serde`]
    /// if the stored document cannot be deserialized.
    pub fn get(&self, id: i64) -> Result<Option<WatchLog>, Error> {
        let doc: Option<String> = self
            .conn
            .query_row(
                "SELECT doc FROM watch_log WHERE id = ?1",
                params![id],
                |row| row.get(0),
            )
            .optional()?;
        let Some(doc) = doc else {
            return Ok(None);
        };
        let log = decode(id, &doc)?;
        let film_id = log.film_id.clone();
        let logs = self.hydrate(vec![log], Some(&film_id))?;
        Ok(logs.into_iter().next())
    }

    /// List all logs, most recently watched first.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a read failure, or [`Error::Serde`]
    /// if a stored document cannot be deserialized.
    pub fn list(&self) -> Result<Vec<WatchLog>, Error> {
        let mut stmt = self
            .conn
            .prepare("SELECT id, doc FROM watch_log ORDER BY watched_at_ms DESC, id DESC")?;
        let rows = stmt.query_map([], |row| {
            Ok((row.get::<_, i64>(0)?, row.get::<_, String>(1)?))
        })?;
        let mut logs = Vec::new();
        for row in rows {
            let (id, doc) = row?;
            logs.push(decode(id, &doc)?);
        }
        self.hydrate(logs, None)
    }

    /// List readable logs while counting unparseable rows.
    ///
    /// Used by the app snapshot so one corrupt stored document does not make
    /// the entire library, statistics, and settings screens unusable. The
    /// corrupt rows stay in the database and are still included in exports.
    pub(crate) fn list_lossy(&self) -> Result<(Vec<WatchLog>, usize), Error> {
        let mut stmt = self
            .conn
            .prepare("SELECT id, doc FROM watch_log ORDER BY watched_at_ms DESC, id DESC")?;
        let rows = stmt.query_map([], |row| {
            Ok((row.get::<_, i64>(0)?, row.get::<_, String>(1)?))
        })?;
        let mut logs = Vec::new();
        let mut skipped = 0usize;
        for row in rows {
            let (id, doc) = row?;
            match decode(id, &doc) {
                Ok(log) => logs.push(log),
                Err(Error::Serde(_)) => skipped += 1,
                Err(error) => return Err(error),
            }
        }
        let logs = self.hydrate(logs, None)?;
        Ok((logs, skipped))
    }

    /// The viewings of one film, most recent first.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a read failure, or [`Error::Serde`] if a
    /// stored document cannot be deserialized.
    pub fn film_logs(&self, film_id: &FilmId) -> Result<Vec<WatchLog>, Error> {
        let mut stmt = self.conn.prepare(
            "SELECT id, doc FROM watch_log WHERE film_id = ?1 ORDER BY watched_at_ms DESC, id DESC",
        )?;
        let rows = stmt.query_map(params![film_id.key()], |row| {
            Ok((row.get::<_, i64>(0)?, row.get::<_, String>(1)?))
        })?;
        let mut logs = Vec::new();
        for row in rows {
            let (id, doc) = row?;
            logs.push(decode(id, &doc)?);
        }
        self.hydrate(logs, Some(film_id))
    }

    /// Delete a log by its row id. Returns whether a row was deleted.
    ///
    /// The remaining viewings of the film are recounted on the next read.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a write failure.
    pub fn delete(&self, id: i64) -> Result<bool, Error> {
        let n = self
            .conn
            .execute("DELETE FROM watch_log WHERE id = ?1", params![id])?;
        Ok(n > 0)
    }

    /// Update a log by its row id. The supplied `rewatch`/`watch_count` are
    /// ignored and recomputed on read.
    ///
    /// # Errors
    ///
    /// Returns [`Error::LogNotFound`] if `log.id` is not stored,
    /// [`Error::Sqlite`] on a write failure, or a validation error if the
    /// log is invalid.
    pub fn update(&self, mut log: WatchLog) -> Result<WatchLog, Error> {
        let exists = self
            .conn
            .query_row(
                "SELECT 1 FROM watch_log WHERE id = ?1",
                params![log.id],
                |_| Ok(()),
            )
            .optional()?
            .is_some();
        if !exists {
            return Err(Error::LogNotFound { id: log.id });
        }
        log.rewatch = false;
        log.watch_count = None;
        log.set_derived();
        log.validate()?;
        let watched_at_ms = log.watched_at.as_millisecond();
        let doc = serde_json::to_string(&log)?;
        let tx = self.conn.unchecked_transaction()?;
        insert_film_row(
            &tx,
            &FilmMetadata::from_log(&log),
            &Timestamp::now().to_string(),
            true,
        )?;
        tx.execute(
            "UPDATE watch_log SET film_id = ?1, watched_at_ms = ?2, doc = ?3 WHERE id = ?4",
            params![log.film_id.key(), watched_at_ms, doc, log.id],
        )?;
        tx.commit()?;
        self.get(log.id)?.ok_or(Error::LogNotFound { id: log.id })
    }

    /// Insert or update a film's TMDB-sourced metadata.
    ///
    /// The user-owned columns (`favorite`, `watchlisted`) and
    /// `created_at` are preserved on update, so a refresh never loses them.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a write failure, or [`Error::Serde`] if a
    /// JSON column cannot be serialized.
    pub fn upsert_film(&self, film: &FilmMetadata) -> Result<(), Error> {
        let updated = upsert_film_row(&self.conn, film)?;
        if updated == 0 {
            return Err(Error::FilmNotFound);
        }
        Ok(())
    }

    /// Get a film's stored metadata, if present.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a read failure, or [`Error::Serde`] if a
    /// JSON column cannot be deserialized.
    pub fn get_film(&self, film_id: &FilmId) -> Result<Option<FilmMetadata>, Error> {
        let raw = self
            .conn
            .query_row(
                &format!("SELECT {FILM_COLUMNS} FROM films WHERE film_id = ?1"),
                params![film_id.key()],
                RawFilmRow::from_row,
            )
            .optional()?;
        raw.map(film_from_raw).transpose()
    }

    /// All films in the library, with their viewing summaries, ordered by
    /// title.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a read failure, or [`Error::Serde`] if a
    /// JSON column cannot be deserialized.
    pub fn list_films(&self) -> Result<Vec<FilmListEntry>, Error> {
        let mut stmt = self.conn.prepare(
            "SELECT f.film_id, f.tmdb_id, f.title, f.release_year, f.poster_path, \
                    f.collection, f.favorite, f.watchlisted, \
                    COUNT(w.id), MAX(w.watched_at_ms) \
             FROM films f LEFT JOIN watch_log w ON w.film_id = f.film_id \
             GROUP BY f.film_id ORDER BY f.title COLLATE NOCASE",
        )?;
        let rows = stmt.query_map([], |row| {
            Ok((
                RawLibraryFilm::from_row(row)?,
                row.get::<_, i64>(LIBRARY_FILM_COLUMN_COUNT)?,
                row.get::<_, Option<i64>>(LIBRARY_FILM_COLUMN_COUNT + 1)?,
            ))
        })?;
        let mut films = Vec::new();
        for row in rows {
            let (raw, viewings, last) = row?;
            films.push(FilmListEntry {
                film: library_film_from_raw(raw)?,
                viewings: usize::try_from(viewings).unwrap_or(usize::MAX),
                last_watched_at: last.and_then(|ms| Timestamp::from_millisecond(ms).ok()),
            });
        }
        Ok(films)
    }

    /// Mark a film a favorite (or clear it).
    ///
    /// # Errors
    ///
    /// Returns [`Error::FilmNotFound`] if the film is not stored, otherwise
    /// [`Error::Sqlite`].
    pub fn set_favorite(&self, film_id: &FilmId, favorite: bool) -> Result<(), Error> {
        let n = self.conn.execute(
            "UPDATE films SET favorite = ?2 WHERE film_id = ?1",
            params![film_id.key(), i64::from(favorite)],
        )?;
        if n == 0 {
            return Err(Error::FilmNotFound);
        }
        Ok(())
    }

    /// Put a film on (or remove it from) the watchlist.
    ///
    /// # Errors
    ///
    /// Returns [`Error::FilmNotFound`] if the film is not stored, otherwise
    /// [`Error::Sqlite`].
    pub fn set_watchlisted(&self, film_id: &FilmId, watchlisted: bool) -> Result<(), Error> {
        let n = self.conn.execute(
            "UPDATE films SET watchlisted = ?2 WHERE film_id = ?1",
            params![film_id.key(), i64::from(watchlisted)],
        )?;
        if n == 0 {
            return Err(Error::FilmNotFound);
        }
        Ok(())
    }

    /// Aggregate statistics over all stored logs.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a read failure, or [`Error::Serde`] if a
    /// stored document cannot be deserialized.
    pub fn stats(&self) -> Result<Stats, Error> {
        self.stats_in_range(None, None)
    }

    /// Aggregate statistics over logs whose `watched_at` falls in the
    /// half-open interval `[start, end)`. `None` leaves that side unbounded.
    ///
    /// Rewatch classification always uses a film's complete history, even when
    /// the viewing itself falls inside the range. Film-level counts (distinct
    /// films, rewatched films, top rewatched films, and the certification
    /// breakdown) are limited to viewings in the range; a film counts as
    /// rewatched when at least one in-range viewing is a repeat.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a read failure, or [`Error::Serde`] if a
    /// stored document cannot be deserialized.
    pub fn stats_in_range(
        &self,
        start: Option<Timestamp>,
        end: Option<Timestamp>,
    ) -> Result<Stats, Error> {
        let mut stmt = self
            .conn
            .prepare("SELECT id, doc FROM watch_log ORDER BY watched_at_ms, id")?;
        let mut rows = stmt.query([])?;
        let mut logs = Vec::new();
        while let Some(row) = rows.next()? {
            let id: i64 = row.get(0)?;
            let doc: String = row.get(1)?;
            logs.push(decode(id, &doc)?);
        }
        self.stats_for_ordered_logs(logs.iter(), start, end)
    }

    /// Aggregate statistics from already-decoded logs, preserving complete
    /// rewatch history even when only a range is requested. Callers must pass
    /// logs in `(watched_at, id)` order.
    fn stats_for_ordered_logs<'a>(
        &self,
        logs: impl IntoIterator<Item = &'a WatchLog>,
        start: Option<Timestamp>,
        end: Option<Timestamp>,
    ) -> Result<Stats, Error> {
        let films = self.film_aggregates()?;
        let board = self.settings()?.selected_board;
        let mut accumulator = StatsAccumulator::default();
        for log in logs {
            accumulator.record(log, &films, &board, start, end);
        }
        Ok(accumulator.finish())
    }

    /// Aggregate all-time statistics from hydrated logs without decoding the
    /// stored documents a second time.
    pub(crate) fn stats_from_logs(&self, logs: &[WatchLog]) -> Result<Stats, Error> {
        let mut ordered: Vec<&WatchLog> = logs.iter().collect();
        ordered.sort_by_key(|log| (log.watched_at, log.id));
        self.stats_for_ordered_logs(ordered, None, None)
    }

    /// The per-film inputs [`Store::stats_in_range`] needs. `runtime_minutes`
    /// is `None` when the runtime is missing or non-positive.
    fn film_aggregates(&self) -> Result<HashMap<FilmId, FilmAggregate>, Error> {
        let mut stmt = self.conn.prepare(
            "SELECT film_id, title, release_year, genres, runtime_minutes, certifications \
             FROM films",
        )?;
        let rows = stmt.query_map([], |row| {
            Ok((
                row.get::<_, String>(0)?,
                row.get::<_, String>(1)?,
                row.get::<_, Option<i32>>(2)?,
                row.get::<_, String>(3)?,
                row.get::<_, Option<i64>>(4)?,
                row.get::<_, Option<String>>(5)?,
            ))
        })?;
        let mut aggregates = HashMap::new();
        for row in rows {
            let (key, title, release_year, genres, runtime, certifications) = row?;
            let Ok(film_id) = FilmId::from_key(&key) else {
                continue;
            };
            let genres: Vec<Genre> = serde_json::from_str(&genres)?;
            let certifications = certifications
                .as_deref()
                .map(serde_json::from_str)
                .transpose()?;
            aggregates.insert(
                film_id,
                FilmAggregate {
                    title,
                    release_year,
                    genres: genres.into_iter().map(|g| g.name).collect(),
                    runtime_minutes: runtime
                        .filter(|m| *m > 0)
                        .map(|m| u64::try_from(m).unwrap_or(0)),
                    certifications,
                },
            );
        }
        Ok(aggregates)
    }

    /// The database file path this store is open on (`:memory:` for
    /// in-memory stores).
    #[must_use]
    pub fn path(&self) -> &Path {
        match self.conn.path() {
            Some(path) => Path::new(path),
            None => Path::new(":memory:"),
        }
    }

    /// The stored [`Settings`].
    ///
    /// The default when nothing is stored yet.
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a read failure, or [`Error::Serde`] if
    /// the stored document cannot be deserialized.
    pub fn settings(&self) -> Result<Settings, Error> {
        let value: Option<String> = self
            .conn
            .query_row(
                "SELECT value FROM settings WHERE key = ?1",
                params![SETTINGS_KEY],
                |row| row.get(0),
            )
            .optional()?;
        match value {
            Some(value) => Ok(serde_json::from_str(&value)?),
            None => Ok(Settings::default()),
        }
    }

    /// Persist the selected rating board (other settings keep their stored
    /// values).
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a write failure, or [`Error::Serde`]
    /// if the settings cannot be serialized to JSON.
    pub fn set_selected_board(&self, board: &str) -> Result<(), Error> {
        self.update_settings(|settings| board.clone_into(&mut settings.selected_board))
    }

    /// Persist the built-in updater's release channel (other settings keep
    /// their stored values).
    ///
    /// # Errors
    ///
    /// Returns [`Error::Sqlite`] on a write failure, or [`Error::Serde`]
    /// if the settings cannot be serialized to JSON.
    pub fn set_update_channel(&self, channel: UpdateChannel) -> Result<(), Error> {
        self.update_settings(|settings| settings.update_channel = channel)
    }

    /// Apply one settings change and write the whole document back.
    fn update_settings(&self, update: impl FnOnce(&mut Settings)) -> Result<(), Error> {
        let mut settings = self.settings()?;
        update(&mut settings);
        let value = serde_json::to_string(&settings)?;
        self.conn.execute(
            "INSERT INTO settings (key, value) VALUES (?1, ?2)
             ON CONFLICT(key) DO UPDATE SET value = excluded.value",
            params![SETTINGS_KEY, value],
        )?;
        Ok(())
    }

    /// Write a consistent copy of the database to `dest` via SQLite's online
    /// backup API. Any existing file at `dest` is replaced.
    ///
    /// # Errors
    ///
    /// Returns [`Error::InvalidExport`] if `dest` resolves to the live
    /// database, [`Error::Io`] if the destination cannot be removed,
    /// otherwise [`Error::Sqlite`].
    pub fn export_to(&self, dest: impl AsRef<Path>) -> Result<(), Error> {
        let dest = dest.as_ref();
        if path_is_live_database_or_sidecar(dest, self.path()) {
            return Err(Error::InvalidExport {
                detail: "destination is the live database or one of its companion files".to_owned(),
            });
        }
        if dest.exists() {
            std::fs::remove_file(dest)?;
        }
        let mut out = Connection::open(dest)?;
        let backup = Backup::new(&self.conn, &mut out)?;
        backup.run_to_completion(100, Duration::from_millis(10), None)?;
        Ok(())
    }

    /// Replace the database contents with the file at `src`.
    ///
    /// The file is validated first (schema version and integrity check), so a
    /// corrupt or unrelated file never replaces live data.
    ///
    /// # Errors
    ///
    /// Returns [`Error::InvalidImport`] if `src` is the live database, is not
    /// a database, has an unusable schema version, or fails the integrity
    /// check; otherwise [`Error::Sqlite`].
    pub fn import_from(&mut self, src: impl AsRef<Path>) -> Result<(), Error> {
        let src = src.as_ref();
        if path_is_live_database_or_sidecar(src, self.path()) {
            return Err(Error::InvalidImport {
                detail: "source is the live database or one of its companion files".to_owned(),
            });
        }
        let invalid = |detail: String| Error::InvalidImport { detail };
        let source = Connection::open_with_flags(src, OpenFlags::SQLITE_OPEN_READ_ONLY)
            .map_err(|e| invalid(format!("could not open import file: {e}")))?;
        let version: i64 = source
            .pragma_query_value(None, "user_version", |row| row.get(0))
            .map_err(|e| invalid(e.to_string()))?;
        if version == 0 || version > SCHEMA_VERSION {
            return Err(invalid(format!("unsupported schema version {version}")));
        }
        ensure_integrity(&source).map_err(invalid)?;

        // Validate and migrate a private copy first. The live database is only
        // touched after every row, constraint, and migration has succeeded.
        let mut validation_conn =
            Connection::open_in_memory().map_err(|e| invalid(e.to_string()))?;
        {
            let backup =
                Backup::new(&source, &mut validation_conn).map_err(|e| invalid(e.to_string()))?;
            backup
                .run_to_completion(100, Duration::from_millis(10), None)
                .map_err(|e| invalid(e.to_string()))?;
        }
        drop(source);
        configure(&validation_conn).map_err(|e| invalid(e.to_string()))?;
        let validation_store = Self {
            conn: validation_conn,
        };
        validation_store
            .migrate()
            .map_err(|e| invalid(e.to_string()))?;
        validation_store
            .validate_contents()
            .map_err(|e| invalid(e.to_string()))?;

        let backup = Backup::new(&validation_store.conn, &mut self.conn)?;
        backup.run_to_completion(100, Duration::from_millis(10), None)?;
        drop(backup);
        configure(&self.conn)?;
        Ok(())
    }

    /// Validate every table, row, and relationship in a store after migration.
    fn validate_contents(&self) -> Result<(), Error> {
        ensure_integrity(&self.conn).map_err(|detail| Error::InvalidImport { detail })?;
        let mut foreign_keys = self.conn.prepare("PRAGMA foreign_key_check")?;
        let mut foreign_key_rows = foreign_keys.query([])?;
        if foreign_key_rows.next()?.is_some() {
            return Err(Error::InvalidImport {
                detail: "database has foreign-key violations".to_owned(),
            });
        }
        drop(foreign_key_rows);
        drop(foreign_keys);
        let _ = self.settings()?;
        let films = self.list_films()?;
        for entry in &films {
            let _ = self.get_film(&entry.film.film_id)?;
        }
        let logs = self.list()?;
        for log in &logs {
            log.validate()?;
        }
        let _ = self.stats()?;
        Ok(())
    }

    /// Apply pending migrations.
    fn migrate(&self) -> Result<(), Error> {
        let version: i64 = self
            .conn
            .query_row("PRAGMA user_version", [], |row| row.get(0))?;
        match version {
            0 => self.create_schema(),
            1 => {
                self.migrate_v1_to_v2()?;
                self.migrate_v2_to_v3()
            }
            2 => self.migrate_v2_to_v3(),
            3 => Ok(()),
            v => Err(Error::SchemaTooNew { version: v }),
        }
    }

    /// Create the current schema and stamp [`SCHEMA_VERSION`].
    fn create_schema(&self) -> Result<(), Error> {
        let tx = self.conn.unchecked_transaction()?;
        tx.execute_batch(
            "CREATE TABLE IF NOT EXISTS films (
                film_id TEXT PRIMARY KEY NOT NULL,
                tmdb_id INTEGER,
                imdb_id TEXT,
                title TEXT NOT NULL,
                original_title TEXT,
                release_date TEXT,
                release_year INTEGER,
                runtime_minutes INTEGER,
                overview TEXT,
                tagline TEXT,
                original_language TEXT,
                poster_path TEXT,
                backdrop_path TEXT,
                vote_average REAL,
                vote_count INTEGER,
                popularity REAL,
                adult INTEGER NOT NULL DEFAULT 0,
                genres TEXT NOT NULL DEFAULT '[]',
                \"cast\" TEXT NOT NULL DEFAULT '[]',
                certifications TEXT,
                collection TEXT,
                favorite INTEGER NOT NULL DEFAULT 0,
                watchlisted INTEGER NOT NULL DEFAULT 0,
                metadata_refreshed_at TEXT,
                created_at TEXT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS films_title ON films(title);
            CREATE INDEX IF NOT EXISTS films_tmdb_id ON films(tmdb_id);
            CREATE TABLE IF NOT EXISTS watch_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                film_id TEXT NOT NULL REFERENCES films(film_id) ON DELETE CASCADE,
                watched_at_ms INTEGER NOT NULL,
                doc TEXT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS watch_log_watched_at ON watch_log(watched_at_ms DESC);
            CREATE INDEX IF NOT EXISTS watch_log_film ON watch_log(film_id, watched_at_ms);
            CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);",
        )?;
        tx.pragma_update(None, "user_version", SCHEMA_VERSION)?;
        tx.commit()?;
        Ok(())
    }

    /// Migrate a v1 database (one JSON document per row, no `films` table) to
    /// v2, preserving every log.
    fn migrate_v1_to_v2(&self) -> Result<(), Error> {
        self.conn.pragma_update(None, "foreign_keys", "OFF")?;
        let result = (|| -> Result<(), Error> {
            let tx = self.conn.unchecked_transaction()?;
            let rows: Vec<(i64, String, String)> = {
                let mut stmt = tx.prepare("SELECT id, watched_at, doc FROM watch_log")?;
                let mapped = stmt.query_map([], |row| {
                    Ok((
                        row.get::<_, i64>(0)?,
                        row.get::<_, String>(1)?,
                        row.get::<_, String>(2)?,
                    ))
                })?;
                mapped.collect::<Result<Vec<_>, _>>()?
            };
            tx.execute_batch(
                "CREATE TABLE films (
                    film_id TEXT PRIMARY KEY NOT NULL,
                    tmdb_id INTEGER,
                    imdb_id TEXT,
                    title TEXT NOT NULL,
                    original_title TEXT,
                    release_date TEXT,
                    release_year INTEGER,
                    runtime_minutes INTEGER,
                    overview TEXT,
                    tagline TEXT,
                    original_language TEXT,
                    poster_path TEXT,
                    backdrop_path TEXT,
                    vote_average REAL,
                    vote_count INTEGER,
                    popularity REAL,
                    adult INTEGER NOT NULL DEFAULT 0,
                    genres TEXT NOT NULL DEFAULT '[]',
                    \"cast\" TEXT NOT NULL DEFAULT '[]',
                    certifications TEXT,
                    collection TEXT,
                    tags TEXT NOT NULL DEFAULT '[]',
                    favorite INTEGER NOT NULL DEFAULT 0,
                    watchlisted INTEGER NOT NULL DEFAULT 0,
                    metadata_refreshed_at TEXT,
                    created_at TEXT NOT NULL
                );
                CREATE TABLE watch_log_v2 (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    film_id TEXT NOT NULL REFERENCES films(film_id) ON DELETE CASCADE,
                    watched_at_ms INTEGER NOT NULL,
                    doc TEXT NOT NULL
                );",
            )?;
            for (id, watched_at, doc) in rows {
                let log: WatchLog =
                    serde_json::from_str(&doc).map_err(|_| Error::InvalidStoredLog { id })?;
                log.validate().map_err(|_| Error::InvalidStoredLog { id })?;
                let watched_at_ms = watched_at
                    .parse::<Timestamp>()
                    .map_err(|_| Error::InvalidStoredLog { id })?
                    .as_millisecond();
                let film = FilmMetadata::from_log(&log);
                insert_film_row(&tx, &film, &Timestamp::now().to_string(), true)?;
                tx.execute(
                    "INSERT INTO watch_log_v2 (id, film_id, watched_at_ms, doc) VALUES (?1, ?2, ?3, ?4)",
                    params![id, log.film_id.key(), watched_at_ms, doc],
                )?;
            }
            tx.execute_batch(
                "DROP TABLE watch_log;
                 ALTER TABLE watch_log_v2 RENAME TO watch_log;
                 CREATE INDEX watch_log_watched_at ON watch_log(watched_at_ms DESC);
                 CREATE INDEX watch_log_film ON watch_log(film_id, watched_at_ms);
                 CREATE INDEX films_title ON films(title);
                 CREATE INDEX films_tmdb_id ON films(tmdb_id);",
            )?;
            tx.pragma_update(None, "user_version", 2)?;
            tx.commit()?;
            Ok(())
        })();
        // `PRAGMA foreign_keys` is a no-op inside a transaction, so re-enable
        // it only after the closure (and its transaction) has finished.
        self.conn.pragma_update(None, "foreign_keys", "ON")?;
        result
    }

    /// Drop the unused `films.tags` column and stamp v3 atomically.
    fn migrate_v2_to_v3(&self) -> Result<(), Error> {
        let tx = self.conn.unchecked_transaction()?;
        let has_tags: i64 = tx.query_row(
            "SELECT COUNT(*) FROM pragma_table_info('films') WHERE name = 'tags'",
            [],
            |row| row.get(0),
        )?;
        if has_tags > 0 {
            tx.execute_batch("ALTER TABLE films DROP COLUMN tags;")?;
        }
        tx.pragma_update(None, "user_version", 3)?;
        tx.commit()?;
        Ok(())
    }

    /// The display columns of the films a hydration pass needs, keyed by
    /// [`FilmId::key`]. Scoped to one film when `film_id` is given.
    fn film_display_map(
        &self,
        film_id: Option<&FilmId>,
    ) -> Result<HashMap<String, FilmDisplay>, Error> {
        let mut stmt = self.conn.prepare(&format!(
            "SELECT film_id, title, imdb_id, tmdb_id, release_year, poster_path, \
                    certifications FROM films{}",
            if film_id.is_some() {
                " WHERE film_id = ?1"
            } else {
                ""
            }
        ))?;
        let mut rows = match film_id {
            Some(id) => stmt.query(params![id.key()])?,
            None => stmt.query([])?,
        };
        let mut map = HashMap::new();
        while let Some(row) = rows.next()? {
            let certifications: Option<String> = row.get(6)?;
            map.insert(
                row.get(0)?,
                FilmDisplay {
                    title: row.get(1)?,
                    imdb_id: row.get(2)?,
                    tmdb_id: row.get(3)?,
                    release_year: row.get(4)?,
                    poster_path: row.get(5)?,
                    certifications: certifications
                        .as_deref()
                        .map(serde_json::from_str)
                        .transpose()?,
                },
            );
        }
        Ok(map)
    }

    /// Each viewing's `(total viewings of its film, chronological ordinal)`.
    /// Scoped to one film when `film_id` is given.
    fn view_counts(&self, film_id: Option<&FilmId>) -> Result<HashMap<i64, (i32, i32)>, Error> {
        let mut stmt = self.conn.prepare(&format!(
            "SELECT id, \
                    COUNT(*) OVER (PARTITION BY film_id), \
                    ROW_NUMBER() OVER (PARTITION BY film_id ORDER BY watched_at_ms, id) \
             FROM watch_log{}",
            if film_id.is_some() {
                " WHERE film_id = ?1"
            } else {
                ""
            }
        ))?;
        let mut rows = match film_id {
            Some(id) => stmt.query(params![id.key()])?,
            None => stmt.query([])?,
        };
        let mut map = HashMap::new();
        while let Some(row) = rows.next()? {
            let id: i64 = row.get(0)?;
            let total: i64 = row.get(1)?;
            let ordinal: i64 = row.get(2)?;
            map.insert(
                id,
                (
                    i32::try_from(total).unwrap_or(i32::MAX),
                    i32::try_from(ordinal).unwrap_or(i32::MAX),
                ),
            );
        }
        Ok(map)
    }

    /// Overwrite each log's film-derived columns from `films`, refresh its
    /// format summary, and set the store-derived `rewatch`/`watch_count`.
    /// The lookups are scoped to one film when `film_id` is given.
    fn hydrate(
        &self,
        logs: Vec<WatchLog>,
        film_id: Option<&FilmId>,
    ) -> Result<Vec<WatchLog>, Error> {
        if logs.is_empty() {
            return Ok(logs);
        }
        let films = self.film_display_map(film_id)?;
        let counts = self.view_counts(film_id)?;
        let mut hydrated = Vec::with_capacity(logs.len());
        for mut log in logs {
            if let Some(film) = films.get(&log.film_id.key()) {
                log.title.clone_from(&film.title);
                log.imdb_id.clone_from(&film.imdb_id);
                log.tmdb_id = film.tmdb_id;
                log.release_year = film.release_year;
                log.poster_path.clone_from(&film.poster_path);
                log.certifications.clone_from(&film.certifications);
            }
            log.set_derived();
            let (total, ordinal) = counts.get(&log.id).copied().unwrap_or((1, 1));
            log.watch_count = Some(total);
            log.rewatch = ordinal > 1;
            hydrated.push(log);
        }
        Ok(hydrated)
    }
}

/// Apply the store's connection pragmas.
fn configure(conn: &Connection) -> Result<(), Error> {
    conn.busy_timeout(Duration::from_secs(5))?;
    let _: String = conn.query_row("PRAGMA journal_mode=WAL", [], |row| row.get(0))?;
    conn.pragma_update(None, "synchronous", "NORMAL")?;
    conn.pragma_update(None, "foreign_keys", "ON")?;
    Ok(())
}

/// Run SQLite's full integrity check and return its first failure detail.
fn ensure_integrity(conn: &Connection) -> Result<(), String> {
    let mut stmt = conn
        .prepare("PRAGMA integrity_check")
        .map_err(|error| error.to_string())?;
    let rows = stmt
        .query_map([], |row| row.get::<_, String>(0))
        .map_err(|error| error.to_string())?;
    let results = rows
        .collect::<Result<Vec<_>, _>>()
        .map_err(|error| error.to_string())?;
    if results.len() == 1 && results[0].eq_ignore_ascii_case("ok") {
        Ok(())
    } else {
        Err(results
            .into_iter()
            .next()
            .unwrap_or_else(|| "integrity check failed".to_owned()))
    }
}

/// Whether `candidate` resolves to `live` or one of its SQLite companion files.
fn path_is_live_database_or_sidecar(candidate: &Path, live: &Path) -> bool {
    if live == Path::new(":memory:") {
        return false;
    }
    let resolve = |path: &Path| {
        path.canonicalize().ok().or_else(|| {
            let absolute = std::path::absolute(path).ok()?;
            let parent = absolute.parent()?.canonicalize().ok()?;
            Some(parent.join(absolute.file_name()?))
        })
    };
    let Some(live_path) = resolve(live) else {
        return false;
    };
    let Some(candidate_path) = resolve(candidate) else {
        return false;
    };
    for suffix in ["", "-wal", "-shm", "-journal"] {
        let mut name = live_path.as_os_str().to_os_string();
        name.push(suffix);
        if candidate_path.as_os_str() == name.as_os_str() {
            return true;
        }
    }
    false
}

/// Choose a unique pre-migration backup path beside `path`.
fn next_migration_backup_path(path: &Path, version: i64) -> PathBuf {
    let file_name = path
        .file_name()
        .and_then(|name| name.to_str())
        .unwrap_or("watch_log.db");
    let parent = path
        .parent()
        .filter(|parent| !parent.as_os_str().is_empty())
        .unwrap_or_else(|| Path::new("."));
    let timestamp = Timestamp::now().to_string().replace([':', '.'], "-");
    let base = format!("{file_name}.bak-v{version}-{timestamp}");
    let mut candidate = parent.join(&base);
    let mut suffix = 1;
    while candidate.exists() {
        candidate = parent.join(format!("{base}-{suffix}"));
        suffix += 1;
    }
    candidate
}

/// Remove all but the newest [`MAX_MIGRATION_BACKUPS`] backups for `path`.
fn prune_migration_backups(path: &Path) {
    let Some(file_name) = path.file_name().and_then(|name| name.to_str()) else {
        return;
    };
    let parent = path
        .parent()
        .filter(|parent| !parent.as_os_str().is_empty())
        .unwrap_or_else(|| Path::new("."));
    let prefix = format!("{file_name}.bak-v");
    let Ok(entries) = std::fs::read_dir(parent) else {
        return;
    };
    let mut backups: Vec<PathBuf> = entries
        .flatten()
        .map(|entry| entry.path())
        .filter(|candidate| {
            candidate
                .file_name()
                .and_then(|name| name.to_str())
                .is_some_and(|name| name.starts_with(&prefix))
        })
        .collect();
    backups.sort();
    let remove_count = backups.len().saturating_sub(MAX_MIGRATION_BACKUPS);
    for old in backups.into_iter().take(remove_count) {
        let _ = std::fs::remove_file(old);
    }
}

/// Set a backup file to owner-only permissions on Unix-like platforms.
#[cfg(unix)]
fn set_private_file_permissions(path: &Path) -> Result<(), Error> {
    use std::os::unix::fs::PermissionsExt;

    let mut permissions = std::fs::metadata(path)?.permissions();
    permissions.set_mode(0o600);
    std::fs::set_permissions(path, permissions)?;
    Ok(())
}

/// Deserialize a stored log document, stamping the row id that holds it (the
/// row id is authoritative; a migrated or imported document may carry a stale
/// one).
fn decode(id: i64, doc: &str) -> Result<WatchLog, Error> {
    let mut log: WatchLog = serde_json::from_str(doc)?;
    log.id = id;
    Ok(log)
}

/// The display-only film columns [`Store::hydrate`] applies to a log.
struct FilmDisplay {
    title: String,
    imdb_id: Option<String>,
    tmdb_id: Option<i64>,
    release_year: Option<i32>,
    poster_path: Option<String>,
    certifications: Option<Certifications>,
}

/// The per-film inputs [`Store::stats_in_range`] aggregates.
struct FilmAggregate {
    title: String,
    release_year: Option<i32>,
    genres: Vec<String>,
    runtime_minutes: Option<u64>,
    certifications: Option<Certifications>,
}

/// The UTC calendar year and month of an instant.
fn utc_year_month(timestamp: Timestamp) -> (i32, u32) {
    let utc = timestamp.to_zoned_datetime(TimeZone::UTC);
    (
        i32::from(utc.year()),
        u32::try_from(utc.month()).unwrap_or(1),
    )
}

/// Mutable accumulation state for [`Store::stats_in_range`].
#[derive(Default)]
struct StatsAccumulator {
    by_venue: VenueCounts,
    ratings: RatingCounts,
    by_year: BTreeMap<i32, usize>,
    rewatches_by_year: BTreeMap<i32, usize>,
    by_month: BTreeMap<u32, usize>,
    by_family: BTreeMap<String, usize>,
    by_medium: BTreeMap<String, usize>,
    by_flag: BTreeMap<String, usize>,
    by_genre: BTreeMap<String, usize>,
    by_certification: BTreeMap<String, usize>,
    by_decade: BTreeMap<String, usize>,
    total_runtime_minutes: u64,
    runtime_known_viewings: usize,
    genre_known_viewings: usize,
    release_year_known_viewings: usize,
    films_seen: HashSet<FilmId>,
    film_viewings: HashMap<FilmId, (String, usize)>,
    ordinals: HashMap<FilmId, usize>,
    total_viewings: usize,
    rewatches: usize,
    first_viewed_at: Option<Timestamp>,
    last_viewed_at: Option<Timestamp>,
}

impl StatsAccumulator {
    fn record(
        &mut self,
        log: &WatchLog,
        films: &HashMap<FilmId, FilmAggregate>,
        board: &str,
        start: Option<Timestamp>,
        end: Option<Timestamp>,
    ) {
        // Count every viewing for the film so rewatch status reflects the
        // complete history even when this row is outside the range.
        let ordinal = {
            let next = self.ordinals.entry(log.film_id.clone()).or_default();
            *next += 1;
            *next
        };
        let in_range =
            start.is_none_or(|s| log.watched_at >= s) && end.is_none_or(|e| log.watched_at < e);
        if !in_range {
            return;
        }
        self.total_viewings += 1;
        self.first_viewed_at = Some(
            self.first_viewed_at
                .map_or(log.watched_at, |t| t.min(log.watched_at)),
        );
        self.last_viewed_at = Some(
            self.last_viewed_at
                .map_or(log.watched_at, |t| t.max(log.watched_at)),
        );
        if ordinal > 1 {
            self.rewatches += 1;
            let (year, _) = utc_year_month(log.watched_at);
            *self.rewatches_by_year.entry(year).or_default() += 1;
            let title = films
                .get(&log.film_id)
                .map_or_else(|| log.title.clone(), |film| film.title.clone());
            self.film_viewings
                .entry(log.film_id.clone())
                .and_modify(|(_, count)| *count += 1)
                .or_insert((title, 1));
        }
        if self.films_seen.insert(log.film_id.clone()) {
            let certification = films
                .get(&log.film_id)
                .and_then(|film| film.certifications.as_ref())
                .and_then(|certifications| certifications.get(board))
                .unwrap_or("Not rated");
            *self
                .by_certification
                .entry(certification.to_owned())
                .or_default() += 1;
        }
        match log.venue {
            Venue::Theatre => self.by_venue.theatre += 1,
            Venue::Home => self.by_venue.home += 1,
        }
        match log.rating {
            Some(Rating::Up) => self.ratings.up += 1,
            Some(Rating::Down) => self.ratings.down += 1,
            None => self.ratings.unrated += 1,
        }
        if let Some(film) = films.get(&log.film_id) {
            if !film.genres.is_empty() {
                self.genre_known_viewings += 1;
            }
            for name in &film.genres {
                *self.by_genre.entry(name.clone()).or_default() += 1;
            }
            if let Some(minutes) = film.runtime_minutes {
                self.total_runtime_minutes += minutes;
                self.runtime_known_viewings += 1;
            }
            if let Some(year) = film.release_year {
                self.release_year_known_viewings += 1;
                let decade = year.div_euclid(10) * 10;
                *self.by_decade.entry(format!("{decade}s")).or_default() += 1;
            }
        }
        let (year, month) = utc_year_month(log.watched_at);
        *self.by_year.entry(year).or_default() += 1;
        *self.by_month.entry(month).or_default() += 1;
        count_format(
            log.format.as_ref(),
            &mut self.by_family,
            &mut self.by_medium,
            &mut self.by_flag,
        );
    }

    fn finish(self) -> Stats {
        let mut by_home_group: BTreeMap<String, usize> = BTreeMap::new();
        for (key, count) in &self.by_medium {
            *by_home_group
                .entry(home_medium_group_for_key(key).to_owned())
                .or_default() += count;
        }
        let viewings_by_month = self
            .by_month
            .into_iter()
            .map(|(month, count)| MonthViewings {
                month: MONTH_NAMES
                    .get(usize::try_from(month).unwrap_or(0).saturating_sub(1))
                    .copied()
                    .map_or_else(|| month.to_string(), str::to_owned),
                count,
            })
            .collect();
        let mut top_rewatched_films: Vec<RewatchedFilm> = self
            .film_viewings
            .into_iter()
            .map(|(film_id, (title, repeat_viewings))| RewatchedFilm {
                film_id,
                title,
                repeat_viewings,
            })
            .collect();
        let rewatched_films = top_rewatched_films.len();
        top_rewatched_films.sort_by(|a, b| {
            b.repeat_viewings
                .cmp(&a.repeat_viewings)
                .then_with(|| a.title.to_lowercase().cmp(&b.title.to_lowercase()))
                .then_with(|| a.film_id.key().cmp(&b.film_id.key()))
        });
        top_rewatched_films.truncate(5);
        Stats {
            total_viewings: self.total_viewings,
            distinct_films: self.films_seen.len(),
            viewings_by_venue: self.by_venue,
            viewings_by_year: self.by_year,
            viewings_by_month,
            viewings_by_projection_family: self.by_family,
            viewings_by_medium: self.by_medium,
            viewings_by_home_group: by_home_group,
            viewings_by_flag: self.by_flag,
            ratings: self.ratings,
            viewings_by_genre: self.by_genre,
            films_by_certification: self.by_certification,
            viewings_by_decade: self.by_decade,
            total_runtime_minutes: self.total_runtime_minutes,
            runtime_known_viewings: self.runtime_known_viewings,
            viewings_with_genre_data: self.genre_known_viewings,
            viewings_with_release_year: self.release_year_known_viewings,
            rewatches: self.rewatches,
            rewatched_films,
            rewatches_by_year: self.rewatches_by_year,
            first_viewed_at: self.first_viewed_at,
            last_viewed_at: self.last_viewed_at,
            top_rewatched_films,
        }
    }
}

/// The number of columns read back by [`RawLibraryFilm`].
const LIBRARY_FILM_COLUMN_COUNT: usize = 8;

/// The `films` columns read back by [`RawLibraryFilm`].
struct RawLibraryFilm {
    film_id: String,
    tmdb_id: Option<i64>,
    title: String,
    release_year: Option<i32>,
    poster_path: Option<String>,
    collection: Option<String>,
    favorite: i64,
    watchlisted: i64,
}

impl RawLibraryFilm {
    fn from_row(row: &rusqlite::Row<'_>) -> rusqlite::Result<Self> {
        Ok(Self {
            film_id: row.get(0)?,
            tmdb_id: row.get(1)?,
            title: row.get(2)?,
            release_year: row.get(3)?,
            poster_path: row.get(4)?,
            collection: row.get(5)?,
            favorite: row.get(6)?,
            watchlisted: row.get(7)?,
        })
    }
}

/// Convert a raw library row into a [`LibraryFilm`].
fn library_film_from_raw(raw: RawLibraryFilm) -> Result<LibraryFilm, Error> {
    Ok(LibraryFilm {
        film_id: FilmId::from_key(&raw.film_id)?,
        tmdb_id: raw.tmdb_id,
        title: raw.title,
        release_year: raw.release_year,
        poster_path: raw.poster_path,
        collection: raw
            .collection
            .as_deref()
            .map(serde_json::from_str)
            .transpose()?,
        favorite: raw.favorite != 0,
        watchlisted: raw.watchlisted != 0,
    })
}

/// The `films` columns read back by [`RawFilmRow`].
struct RawFilmRow {
    film_id: String,
    tmdb_id: Option<i64>,
    imdb_id: Option<String>,
    title: String,
    original_title: Option<String>,
    release_date: Option<String>,
    release_year: Option<i32>,
    runtime_minutes: Option<i32>,
    overview: Option<String>,
    tagline: Option<String>,
    original_language: Option<String>,
    poster_path: Option<String>,
    backdrop_path: Option<String>,
    vote_average: Option<f64>,
    vote_count: Option<i64>,
    popularity: Option<f64>,
    adult: i64,
    genres: String,
    cast: String,
    certifications: Option<String>,
    collection: Option<String>,
    favorite: i64,
    watchlisted: i64,
    metadata_refreshed_at: Option<String>,
}

impl RawFilmRow {
    fn from_row(row: &rusqlite::Row<'_>) -> rusqlite::Result<Self> {
        Ok(Self {
            film_id: row.get(0)?,
            tmdb_id: row.get(1)?,
            imdb_id: row.get(2)?,
            title: row.get(3)?,
            original_title: row.get(4)?,
            release_date: row.get(5)?,
            release_year: row.get(6)?,
            runtime_minutes: row.get(7)?,
            overview: row.get(8)?,
            tagline: row.get(9)?,
            original_language: row.get(10)?,
            poster_path: row.get(11)?,
            backdrop_path: row.get(12)?,
            vote_average: row.get(13)?,
            vote_count: row.get(14)?,
            popularity: row.get(15)?,
            adult: row.get(16)?,
            genres: row.get(17)?,
            cast: row.get(18)?,
            certifications: row.get(19)?,
            collection: row.get(20)?,
            favorite: row.get(21)?,
            watchlisted: row.get(22)?,
            metadata_refreshed_at: row.get(23)?,
        })
    }
}

/// Convert a raw `films` row into a [`FilmMetadata`].
fn film_from_raw(raw: RawFilmRow) -> Result<FilmMetadata, Error> {
    Ok(FilmMetadata {
        film_id: FilmId::from_key(&raw.film_id)?,
        tmdb_id: raw.tmdb_id,
        imdb_id: raw.imdb_id,
        title: raw.title,
        original_title: raw.original_title,
        release_date: raw.release_date,
        release_year: raw.release_year,
        runtime_minutes: raw.runtime_minutes,
        overview: raw.overview,
        tagline: raw.tagline,
        original_language: raw.original_language,
        poster_path: raw.poster_path,
        backdrop_path: raw.backdrop_path,
        vote_average: raw.vote_average,
        vote_count: raw.vote_count,
        popularity: raw.popularity,
        adult: raw.adult != 0,
        genres: serde_json::from_str(&raw.genres)?,
        cast: serde_json::from_str(&raw.cast)?,
        certifications: raw
            .certifications
            .as_deref()
            .map(serde_json::from_str)
            .transpose()?,
        collection: raw
            .collection
            .as_deref()
            .map(serde_json::from_str)
            .transpose()?,
        favorite: raw.favorite != 0,
        watchlisted: raw.watchlisted != 0,
        metadata_refreshed_at: raw
            .metadata_refreshed_at
            .as_deref()
            .and_then(|s| s.parse::<Timestamp>().ok()),
    })
}

/// Bind the film columns (plus `created_at`) as `?1..=?25`.
fn film_params(
    film: &FilmMetadata,
    created_at: &str,
) -> Result<Vec<rusqlite::types::Value>, Error> {
    let optional_json = |value: &Option<serde_json::Value>| -> Option<String> {
        value.as_ref().map(ToString::to_string)
    };
    let certifications = film
        .certifications
        .as_ref()
        .map(serde_json::to_value)
        .transpose()?;
    let collection = film
        .collection
        .as_ref()
        .map(serde_json::to_value)
        .transpose()?;
    Ok(vec![
        film.film_id.key().into(),
        film.tmdb_id
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.imdb_id
            .clone()
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.title.clone().into(),
        film.original_title
            .clone()
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.release_date
            .clone()
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.release_year
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.runtime_minutes
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.overview
            .clone()
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.tagline
            .clone()
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.original_language
            .clone()
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.poster_path
            .clone()
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.backdrop_path
            .clone()
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.vote_average
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.vote_count
            .map_or(rusqlite::types::Value::Null, Into::into),
        film.popularity
            .map_or(rusqlite::types::Value::Null, Into::into),
        i64::from(film.adult).into(),
        serde_json::to_string(&film.genres)?.into(),
        serde_json::to_string(&film.cast)?.into(),
        optional_json(&certifications).map_or(rusqlite::types::Value::Null, Into::into),
        optional_json(&collection).map_or(rusqlite::types::Value::Null, Into::into),
        i64::from(film.favorite).into(),
        i64::from(film.watchlisted).into(),
        film.metadata_refreshed_at
            .map(|d| d.to_string())
            .map_or(rusqlite::types::Value::Null, Into::into),
        created_at.to_owned().into(),
    ])
}

/// Insert a film row, ignoring a conflict when `ignore` is set.
fn insert_film_row(
    conn: &Connection,
    film: &FilmMetadata,
    created_at: &str,
    ignore: bool,
) -> Result<usize, Error> {
    let sql = format!(
        "INSERT {} INTO films ({FILM_COLUMNS}, created_at) \
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, \
                 ?15, ?16, ?17, ?18, ?19, ?20, ?21, ?22, ?23, ?24, ?25)",
        if ignore { "OR IGNORE" } else { "" }
    );
    let values = film_params(film, created_at)?;
    Ok(conn.execute(&sql, rusqlite::params_from_iter(values))?)
}

/// Add one log's format to the projection-family (theatre only), release
/// medium, and flag breakdowns. Logs with no stored format contribute nothing.
/// Home viewings have no projection family: the venue cards already separate
/// theatre from home.
fn count_format(
    format: Option<&Format>,
    by_family: &mut BTreeMap<String, usize>,
    by_medium: &mut BTreeMap<String, usize>,
    by_flag: &mut BTreeMap<String, usize>,
) {
    match format {
        Some(Format::Theatre {
            projection,
            three_d,
            hfr,
            dbox,
            ..
        }) => {
            *by_family
                .entry(projection.family_key().to_string())
                .or_default() += 1;
            for (key, on) in [("three_d", *three_d), ("hfr", *hfr), ("dbox", *dbox)] {
                if on {
                    *by_flag.entry(key.to_string()).or_default() += 1;
                }
            }
        }
        Some(Format::Home {
            medium,
            three_d,
            hfr,
        }) => {
            *by_medium.entry(medium.key().to_string()).or_default() += 1;
            for (key, on) in [("three_d", *three_d), ("hfr", *hfr)] {
                if on {
                    *by_flag.entry(key.to_string()).or_default() += 1;
                }
            }
        }
        None => {}
    }
}

/// Insert a film row or update its TMDB-sourced columns, preserving the
/// user-owned columns and `created_at`. Returns the affected row count.
fn upsert_film_row(conn: &Connection, film: &FilmMetadata) -> Result<usize, Error> {
    let sql = format!(
        "INSERT INTO films ({FILM_COLUMNS}, created_at) \
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, \
                 ?15, ?16, ?17, ?18, ?19, ?20, ?21, ?22, ?23, ?24, ?25) \
         ON CONFLICT(film_id) DO UPDATE SET \
             tmdb_id = excluded.tmdb_id, \
             imdb_id = excluded.imdb_id, \
             title = excluded.title, \
             original_title = excluded.original_title, \
             release_date = excluded.release_date, \
             release_year = excluded.release_year, \
             runtime_minutes = excluded.runtime_minutes, \
             overview = excluded.overview, \
             tagline = excluded.tagline, \
             original_language = excluded.original_language, \
             poster_path = excluded.poster_path, \
             backdrop_path = excluded.backdrop_path, \
             vote_average = excluded.vote_average, \
             vote_count = excluded.vote_count, \
             popularity = excluded.popularity, \
             adult = excluded.adult, \
             genres = excluded.genres, \
             \"cast\" = excluded.\"cast\", \
             certifications = excluded.certifications, \
             collection = excluded.collection, \
             metadata_refreshed_at = excluded.metadata_refreshed_at"
    );
    let created_at = film
        .metadata_refreshed_at
        .map_or_else(|| Timestamp::now().to_string(), |d| d.to_string());
    let values = film_params(film, &created_at)?;
    Ok(conn.execute(&sql, rusqlite::params_from_iter(values))?)
}

/// Aggregated statistics over all stored watch logs.
#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize)]
pub struct Stats {
    /// Total viewings (every watch log).
    pub total_viewings: usize,
    /// Number of distinct films.
    pub distinct_films: usize,
    /// Viewings by venue.
    pub viewings_by_venue: VenueCounts,
    /// Viewings by UTC calendar year, ascending.
    pub viewings_by_year: BTreeMap<i32, usize>,
    /// Viewings by UTC calendar month aggregated across all years, January
    /// first. Months with no viewings are omitted.
    pub viewings_by_month: Vec<MonthViewings>,
    /// Theatre viewings by projection family: `dci`, `imax`, or `film`.
    pub viewings_by_projection_family: BTreeMap<String, usize>,
    /// Home viewings by release medium.
    pub viewings_by_medium: BTreeMap<String, usize>,
    /// Home viewings by catalog medium group (`disc`, `tape`,
    /// `digital_broadcast`, or `other` for custom media).
    pub viewings_by_home_group: BTreeMap<String, usize>,
    /// Viewings per presentation flag: `three_d`, `hfr`, or `dbox`.
    pub viewings_by_flag: BTreeMap<String, usize>,
    /// Viewings per rating (up and down).
    pub ratings: RatingCounts,
    /// Viewings per genre name of the logged film, ascending.
    pub viewings_by_genre: BTreeMap<String, usize>,
    /// Seen films by their certification for the selected rating board
    /// ([`Settings::selected_board`]). Films without one use `"Not rated"`.
    pub films_by_certification: BTreeMap<String, usize>,
    /// Viewings grouped by the logged film's release decade, for example
    /// `"1990s"`. Viewings without a release year are omitted.
    pub viewings_by_decade: BTreeMap<String, usize>,
    /// Total runtime of viewings with known film runtimes, in minutes.
    pub total_runtime_minutes: u64,
    /// Viewings whose film has a positive runtime, and so contribute to
    /// [`Stats::total_runtime_minutes`].
    pub runtime_known_viewings: usize,
    /// Viewings whose film has at least one genre, and so contribute to
    /// [`Stats::viewings_by_genre`].
    pub viewings_with_genre_data: usize,
    /// Viewings whose film has a release year, and so contribute to
    /// [`Stats::viewings_by_decade`].
    pub viewings_with_release_year: usize,
    /// Viewings that are not their film's first viewing.
    pub rewatches: usize,
    /// Distinct films with at least one repeat viewing in the selected range.
    pub rewatched_films: usize,
    /// Up to five films with repeat viewings in the selected range, ordered by
    /// repeat-viewing count descending then title.
    pub top_rewatched_films: Vec<RewatchedFilm>,
    /// Rewatch viewings by UTC calendar year, ascending.
    pub rewatches_by_year: BTreeMap<i32, usize>,
    /// First viewing instant in the selected range, if any.
    pub first_viewed_at: Option<Timestamp>,
    /// Most recent viewing instant in the selected range, if any.
    pub last_viewed_at: Option<Timestamp>,
}

/// A film and how many repeat viewings it had in a statistics range.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct RewatchedFilm {
    /// Canonical film identifier.
    pub film_id: FilmId,
    /// The film's stored title.
    pub title: String,
    /// Repeat viewings inside the range.
    pub repeat_viewings: usize,
}

/// Viewings in one calendar month across all years.
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct MonthViewings {
    /// Display label, e.g. `"June"`.
    pub month: String,
    /// Number of viewings in that month.
    pub count: usize,
}

impl Stats {
    /// Rewatch rate: rewatches over total viewings (`0.0` if none).
    ///
    /// Counts are realistically far below `f64`'s 52-bit mantissa, so the
    /// cast cannot lose precision in practice.
    #[must_use]
    #[allow(clippy::cast_precision_loss)]
    pub fn rewatch_rate(&self) -> f64 {
        if self.total_viewings == 0 {
            0.0
        } else {
            self.rewatches as f64 / self.total_viewings as f64
        }
    }
}

/// Viewings broken down by venue.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize)]
pub struct VenueCounts {
    /// Theatrical screenings.
    pub theatre: usize,
    /// Home viewings.
    pub home: usize,
}

/// Viewings broken down by rating.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize)]
pub struct RatingCounts {
    /// Viewings rated thumbs up.
    pub up: usize,
    /// Viewings rated thumbs down.
    pub down: usize,
    /// Viewings with no rating.
    pub unrated: usize,
}

#[cfg(test)]
mod tests {
    use std::collections::BTreeMap;

    use rusqlite::params;

    use super::{MonthViewings, RatingCounts, Store, VenueCounts};
    use crate::domain::{
        Certifications, Dci, FilmId, FilmMetadata, Format, Genre, HomeMedium, Projection, Rating,
        ScreenClass, Venue, WatchLog,
    };
    use crate::error::Error;
    use jiff::{Timestamp, civil::Date, tz::TimeZone};

    /// A UTC civil datetime for tests: `y-month-day hour:00`.
    fn at_utc(y: i32, month: i8, day: i8, hour: i8) -> Timestamp {
        Date::new(i16::try_from(y).unwrap(), month, day)
            .unwrap()
            .at(hour, 0, 0, 0)
            .to_zoned_datetime(TimeZone::UTC)
            .unwrap()
            .timestamp()
    }

    /// A valid log for tests: a [`WatchLog::now`] with a format attached,
    /// matching the venue.
    fn test_log(film_id: FilmId, title: &str, venue: Venue) -> WatchLog {
        let mut log = WatchLog::now(film_id, title, venue);
        let format = if venue == Venue::Home {
            Format::Home {
                medium: HomeMedium::BluRay,
                three_d: false,
                hfr: false,
            }
        } else {
            Format::Theatre {
                projection: Projection::Dci(Dci::Laser4K),
                screen: ScreenClass::Plf,
                three_d: false,
                hfr: false,
                dbox: false,
            }
        };
        log.format = Some(format);
        log
    }

    #[test]
    fn insert_and_get_roundtrip() {
        let store = Store::open_in_memory().unwrap();
        let log = test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        );
        let stored = store.insert(log).unwrap();
        assert!(stored.id > 0);
        let fetched = store.get(stored.id).unwrap().unwrap();
        assert_eq!(fetched, stored);
    }

    #[test]
    fn list_orders_most_recent_first() {
        let store = Store::open_in_memory().unwrap();
        let a = test_log(FilmId::Imdb("tt0000001".into()), "First", Venue::Home);
        let b = test_log(FilmId::Imdb("tt0000002".into()), "Second", Venue::Home);
        let a = store.insert(a).unwrap();
        let b = store.insert(b).unwrap();
        let listed = store.list().unwrap();
        assert_eq!(
            listed,
            vec![b.clone(), a.clone()],
            "most recently inserted should be first"
        );
    }

    #[test]
    fn delete_removes_row() {
        let store = Store::open_in_memory().unwrap();
        let log = test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        );
        let stored = store.insert(log).unwrap();
        assert!(store.delete(stored.id).unwrap());
        assert!(!store.delete(stored.id).unwrap());
        assert!(store.get(stored.id).unwrap().is_none());
    }

    #[test]
    fn lossy_list_skips_corrupt_rows_and_counts_them() {
        let store = Store::open_in_memory().unwrap();
        let film = FilmId::Imdb("tt0137523".into());
        let valid = store
            .insert(test_log(film.clone(), "Fight Club", Venue::Theatre))
            .unwrap();
        store
            .conn
            .execute(
                "INSERT INTO watch_log (film_id, watched_at_ms, doc) VALUES (?1, ?2, ?3)",
                params![
                    film.key(),
                    valid.watched_at.as_millisecond() + 60_000,
                    "not-json"
                ],
            )
            .unwrap();

        let (logs, skipped) = store.list_lossy().unwrap();
        assert_eq!(skipped, 1);
        assert_eq!(logs.len(), 1);
        assert_eq!(logs[0].id, valid.id);
        assert_eq!(logs[0].watch_count, Some(2));
    }

    #[test]
    fn stats_empty_store_is_zeroed() {
        let store = Store::open_in_memory().unwrap();
        let stats = store.stats().unwrap();
        assert_eq!(stats.total_viewings, 0);
        assert_eq!(stats.distinct_films, 0);
        assert_eq!(stats.viewings_by_venue, VenueCounts::default());
        assert_eq!(stats.viewings_by_year, BTreeMap::new());
        assert_eq!(stats.viewings_by_month, Vec::new());
        assert_eq!(stats.ratings, RatingCounts::default());
        assert_eq!(stats.viewings_by_genre, BTreeMap::new());
        assert_eq!(stats.films_by_certification, BTreeMap::new());
        assert_eq!(stats.total_runtime_minutes, 0);
        assert_eq!(stats.rewatches, 0);
        assert_eq!(stats.rewatch_rate(), 0.0);
    }

    /// A stored film row with genres and a runtime, for stats tests.
    fn test_film(film_id: FilmId, title: &str, genres: &[&str], runtime: i32) -> FilmMetadata {
        let mut film = FilmMetadata::from_log(&test_log(film_id, title, Venue::Home));
        film.genres = genres
            .iter()
            .enumerate()
            .map(|(id, name)| Genre {
                id: i32::try_from(id).unwrap(),
                name: (*name).to_owned(),
            })
            .collect();
        film.runtime_minutes = Some(runtime);
        film
    }

    #[test]
    fn stats_include_ratings_genres_runtime_and_bounds() {
        let store = Store::open_in_memory().unwrap();
        let a = FilmId::Imdb("tt0000001".into());
        let b = FilmId::Imdb("tt0000002".into());
        store
            .upsert_film(&test_film(a.clone(), "Film A", &["Drama", "Thriller"], 100))
            .unwrap();
        store
            .upsert_film(&test_film(b.clone(), "Film B", &["Drama"], 120))
            .unwrap();
        let insert = |mut log: WatchLog, at: Timestamp, rating: Option<Rating>| {
            log.watched_at = at;
            log.rating = rating;
            store.insert(log).unwrap();
        };
        let at = |y: i32| at_utc(y, 6, 1, 12);
        insert(
            test_log(a.clone(), "Film A", Venue::Theatre),
            at(2020),
            Some(Rating::Up),
        );
        insert(test_log(a.clone(), "Film A", Venue::Home), at(2021), None);
        insert(
            test_log(b.clone(), "Film B", Venue::Home),
            at(2022),
            Some(Rating::Down),
        );

        let stats = store.stats().unwrap();
        assert_eq!(
            stats.ratings,
            RatingCounts {
                up: 1,
                down: 1,
                unrated: 1
            }
        );
        assert_eq!(stats.total_runtime_minutes, 320);
        assert_eq!(stats.runtime_known_viewings, 3);
        assert_eq!(stats.viewings_with_genre_data, 3);
        assert_eq!(stats.viewings_by_home_group.get("disc"), Some(&2));
        assert_eq!(stats.viewings_by_home_group.get("tape"), None);
        assert_eq!(stats.first_viewed_at, Some(at(2020)));
        assert_eq!(stats.last_viewed_at, Some(at(2022)));
        assert_eq!(
            stats.viewings_by_month,
            vec![MonthViewings {
                month: "June".into(),
                count: 3
            }],
        );
        let mut by_genre = BTreeMap::new();
        by_genre.insert("Drama".to_owned(), 3);
        by_genre.insert("Thriller".to_owned(), 2);
        assert_eq!(stats.viewings_by_genre, by_genre);
    }

    #[test]
    fn export_refuses_live_database_path() {
        let dir = tempfile::tempdir().unwrap();
        let db = dir.path().join("db.sqlite");
        let store = Store::open(&db).unwrap();
        store
            .insert(test_log(
                FilmId::Imdb("tt0137523".into()),
                "Fight Club",
                Venue::Theatre,
            ))
            .unwrap();

        match store.export_to(&db) {
            Err(Error::InvalidExport { detail }) => {
                assert!(detail.contains("live database"), "{detail}");
            }
            other => panic!("expected InvalidExport, got {other:?}"),
        }
        for suffix in ["-wal", "-shm", "-journal"] {
            let mut sidecar = db.as_os_str().to_os_string();
            sidecar.push(suffix);
            let err = store
                .export_to(sidecar)
                .expect_err("export must not target a companion file");
            assert!(matches!(err, Error::InvalidExport { .. }));
        }

        let export = dir.path().join("export.sqlite");
        store.export_to(&export).unwrap();
        let reopened = Store::open(&export).unwrap();
        assert_eq!(reopened.list().unwrap().len(), 1);
    }

    #[test]
    fn stats_aggregate_stored_logs() {
        // film A: 3 viewings (theatre 2020, theatre 2021, home 2021)
        // film B: 2 viewings (home 2021, home 2022)
        let store = Store::open_in_memory().unwrap();
        let a = FilmId::Imdb("tt0000001".into());
        let b = FilmId::Imdb("tt0000002".into());
        let insert = |mut log: WatchLog, year: i32| {
            log.watched_at = at_utc(year, 6, 1, 12);
            store.insert(log).unwrap();
        };
        insert(test_log(a.clone(), "Film A", Venue::Theatre), 2020);
        insert(test_log(a.clone(), "Film A", Venue::Theatre), 2021);
        insert(test_log(a.clone(), "Film A", Venue::Home), 2021);
        insert(test_log(b.clone(), "Film B", Venue::Home), 2021);
        insert(test_log(b.clone(), "Film B", Venue::Home), 2022);

        let stats = store.stats().unwrap();
        assert_eq!(stats.total_viewings, 5);
        assert_eq!(stats.distinct_films, 2);
        assert_eq!(
            stats.viewings_by_venue,
            VenueCounts {
                theatre: 2,
                home: 3
            }
        );
        let mut by_year = BTreeMap::new();
        by_year.insert(2020, 1);
        by_year.insert(2021, 3);
        by_year.insert(2022, 1);
        assert_eq!(stats.viewings_by_year, by_year);
        assert_eq!(stats.rewatches, 3);
        assert_eq!(stats.rewatched_films, 2);
        assert_eq!(stats.rewatches_by_year.get(&2021), Some(&2));
        assert_eq!(stats.rewatches_by_year.get(&2022), Some(&1));
        assert!((stats.rewatch_rate() - 0.6).abs() < 1e-9);
        assert_eq!(
            stats.top_rewatched_films,
            vec![
                super::RewatchedFilm {
                    film_id: a,
                    title: "Film A".into(),
                    repeat_viewings: 2,
                },
                super::RewatchedFilm {
                    film_id: b,
                    title: "Film B".into(),
                    repeat_viewings: 1,
                },
            ]
        );
        assert_eq!(
            stats.viewings_by_month,
            vec![MonthViewings {
                month: "June".into(),
                count: 5
            }],
        );
    }

    #[test]
    fn stats_range_keeps_rewatch_status_from_full_history() {
        let store = Store::open_in_memory().unwrap();
        let a = FilmId::Imdb("tt0000001".into());
        let b = FilmId::Imdb("tt0000002".into());
        let at = |y: i32| at_utc(y, 6, 1, 12);
        let insert = |mut log: WatchLog, year: i32| {
            log.watched_at = at(year);
            store.insert(log).unwrap();
        };
        insert(test_log(a.clone(), "Film A", Venue::Home), 2020);
        insert(test_log(a.clone(), "Film A", Venue::Home), 2021);
        insert(test_log(b.clone(), "Film B", Venue::Home), 2021);
        insert(test_log(b, "Film B", Venue::Home), 2022);

        let stats = store
            .stats_in_range(Some(at(2021)), Some(at(2022)))
            .unwrap();
        assert_eq!(stats.total_viewings, 2);
        assert_eq!(stats.distinct_films, 2);
        assert_eq!(stats.rewatches, 1);
        assert_eq!(stats.rewatched_films, 1);
        assert_eq!(
            stats.top_rewatched_films,
            vec![super::RewatchedFilm {
                film_id: a.clone(),
                title: "Film A".into(),
                repeat_viewings: 1,
            }]
        );
        assert_eq!(stats.viewings_by_year.get(&2021), Some(&2));
        assert_eq!(stats.rewatches_by_year.get(&2021), Some(&1));
        assert_eq!(stats.first_viewed_at, Some(at(2021)));
        assert_eq!(stats.last_viewed_at, Some(at(2021)));

        let year = store
            .stats_in_range(Some(at(2020)), Some(at(2021)))
            .unwrap();
        assert_eq!(year.total_viewings, 1);
        assert_eq!(year.rewatches, 0);
    }

    #[test]
    fn stats_report_decades_and_metadata_coverage() {
        let store = Store::open_in_memory().unwrap();
        let a = FilmId::Imdb("tt0000001".into());
        let b = FilmId::Imdb("tt0000002".into());
        let mut film_a = test_film(a.clone(), "Film A", &["Drama"], 100);
        film_a.release_year = Some(1994);
        let mut film_b = test_film(b.clone(), "Film B", &[], 0);
        film_b.release_year = None;
        store.upsert_film(&film_a).unwrap();
        store.upsert_film(&film_b).unwrap();
        store
            .insert(test_log(a.clone(), "Film A", Venue::Home))
            .unwrap();
        store.insert(test_log(a, "Film A", Venue::Home)).unwrap();
        store.insert(test_log(b, "Film B", Venue::Home)).unwrap();

        let stats = store.stats().unwrap();
        assert_eq!(stats.viewings_by_decade.get("1990s"), Some(&2));
        assert_eq!(stats.viewings_with_release_year, 2);
        assert_eq!(stats.viewings_with_genre_data, 2);
        assert_eq!(stats.runtime_known_viewings, 2);
        assert_eq!(stats.total_runtime_minutes, 200);
    }

    #[test]
    fn stats_aggregate_months_across_years_in_calendar_order() {
        let store = Store::open_in_memory().unwrap();
        let film = FilmId::Imdb("tt0000001".into());
        let insert = |log: WatchLog, year: i32, month: u8| {
            let mut log = log;
            log.watched_at = at_utc(year, i8::try_from(month).unwrap(), 1, 12);
            store.insert(log).unwrap();
        };
        insert(test_log(film.clone(), "Film", Venue::Home), 2022, 1);
        insert(test_log(film.clone(), "Film", Venue::Home), 2020, 1);
        insert(test_log(film.clone(), "Film", Venue::Home), 2021, 12);
        insert(test_log(film.clone(), "Film", Venue::Home), 2023, 2);

        assert_eq!(
            store.stats().unwrap().viewings_by_month,
            vec![
                MonthViewings {
                    month: "January".into(),
                    count: 2
                },
                MonthViewings {
                    month: "February".into(),
                    count: 1
                },
                MonthViewings {
                    month: "December".into(),
                    count: 1
                },
            ],
        );
    }

    #[test]
    fn stats_count_seen_films_by_selected_board_certification() {
        let store = Store::open_in_memory().unwrap();
        let a = FilmId::Imdb("tt0000001".into());
        let b = FilmId::Imdb("tt0000002".into());
        let c = FilmId::Imdb("tt0000003".into());

        let mut film_a = test_film(a.clone(), "Film A", &[], 100);
        film_a.certifications = Some(Certifications::new([
            ("US".to_owned(), "R".to_owned()),
            ("GB".to_owned(), "15".to_owned()),
        ]));
        let mut film_b = test_film(b.clone(), "Film B", &[], 100);
        film_b.certifications = Some(Certifications::new([("US".to_owned(), "PG-13".to_owned())]));
        let film_c = test_film(c.clone(), "Film C", &[], 100);
        for film in [film_a, film_b, film_c] {
            store.upsert_film(&film).unwrap();
        }

        store
            .insert(test_log(a.clone(), "Film A", Venue::Home))
            .unwrap();
        store.insert(test_log(a, "Film A", Venue::Home)).unwrap();
        store.insert(test_log(b, "Film B", Venue::Home)).unwrap();
        store.insert(test_log(c, "Film C", Venue::Home)).unwrap();

        let us = store.stats().unwrap();
        assert_eq!(us.distinct_films, 3);
        let mut expected = BTreeMap::new();
        expected.insert("R".to_owned(), 1);
        expected.insert("PG-13".to_owned(), 1);
        expected.insert("Not rated".to_owned(), 1);
        assert_eq!(us.films_by_certification, expected);

        store.set_selected_board("GB").unwrap();
        let gb = store.stats().unwrap();
        let mut expected = BTreeMap::new();
        expected.insert("15".to_owned(), 1);
        expected.insert("Not rated".to_owned(), 2);
        assert_eq!(gb.films_by_certification, expected);
    }

    #[test]
    fn stats_home_groups_follow_stored_medium_keys() {
        let store = Store::open_in_memory().unwrap();
        let film = FilmId::Imdb("tt0000001".into());
        // A legacy custom value that now matches the built-in VHS key is
        // labelled VHS and belongs in the Tape group, like the built-in.
        let mut legacy_vhs = test_log(film.clone(), "Film", Venue::Home);
        legacy_vhs.format = Some(Format::Home {
            medium: HomeMedium::Custom("vhs".into()),
            three_d: false,
            hfr: false,
        });
        store.insert(legacy_vhs).unwrap();
        let mut vcd = test_log(film, "Film", Venue::Home);
        vcd.format = Some(Format::Home {
            medium: HomeMedium::Vcd,
            three_d: false,
            hfr: false,
        });
        store.insert(vcd).unwrap();

        let stats = store.stats().unwrap();
        assert_eq!(stats.viewings_by_medium.get("vhs"), Some(&1));
        assert_eq!(stats.viewings_by_medium.get("vcd"), Some(&1));
        assert_eq!(stats.viewings_by_home_group.get("tape"), Some(&1));
        assert_eq!(stats.viewings_by_home_group.get("disc"), Some(&1));
        assert_eq!(stats.viewings_by_home_group.get("other"), None);
    }
}
