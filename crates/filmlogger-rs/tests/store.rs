//! Integration tests for the SQLite store, using temp files where
//! cross-instance behaviour (migration, export/import) is under test.

use std::path::PathBuf;

use filmlogger_rs::domain::{Dci, FilmId, Format, HomeMedium, Projection, ScreenClass};
use filmlogger_rs::{
    CastMember, Certifications, CollectionRef, Error, FilmMetadata, Genre, Store, UpdateChannel,
    Venue, WatchLog,
};
use rusqlite::Connection;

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

fn at(iso: &str) -> jiff::Timestamp {
    iso.parse().unwrap()
}

#[test]
fn data_persists_across_reopen() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");

    // Insert through one store instance, then drop it.
    {
        let store = Store::open(&path).unwrap();
        let log = test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        )
        .with_notes("great movie");
        let stored = store.insert(log).unwrap();
        assert!(stored.id > 0);
    }

    // Reopen the same file: the row must still be there, intact.
    let store = Store::open(&path).unwrap();
    let fetched = store.get(1).unwrap().unwrap();
    assert_eq!(fetched.title, "Fight Club");
    assert_eq!(fetched.film_id, FilmId::Imdb("tt0137523".into()));
    assert_eq!(fetched.venue, Venue::Theatre);
    assert_eq!(fetched.notes.as_deref(), Some("great movie"));
    assert_eq!(fetched.format_summary, "4K laser · PLF");

    // A second log lists before the first (most recently watched first).
    let second = test_log(FilmId::Tmdb(551), "Second Film", Venue::Home);
    let stored_second = store.insert(second).unwrap();
    let listed = store.list().unwrap();
    assert_eq!(listed.len(), 2);
    assert_eq!(listed[0].id, stored_second.id);
}

#[test]
fn rewatch_and_watch_count_derived_from_prior_appearances() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    let store = Store::open(&path).unwrap();

    // First viewing of the film: not a rewatch, watch count 1.
    let first = store
        .insert(test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        ))
        .unwrap();
    assert!(!first.rewatch);
    assert_eq!(first.watch_count, Some(1));

    // Second viewing of the same film: a rewatch, watch count 2.
    let second = store
        .insert(test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        ))
        .unwrap();
    assert!(second.rewatch);
    assert_eq!(second.watch_count, Some(2));

    // A different film is counted independently.
    let other = store
        .insert(test_log(
            FilmId::Imdb("tt0000001".into()),
            "Other",
            Venue::Home,
        ))
        .unwrap();
    assert!(!other.rewatch);
    assert_eq!(other.watch_count, Some(1));
}

#[test]
fn settings_default_and_selected_board_persists() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    let store = Store::open(&path).unwrap();

    // Nothing stored yet: the default board and stable channel.
    assert_eq!(store.settings().unwrap().selected_board, "US");
    assert_eq!(
        store.settings().unwrap().update_channel,
        UpdateChannel::Stable
    );

    store.set_selected_board("DE").unwrap();
    store.set_update_channel(UpdateChannel::Prerelease).unwrap();
    assert_eq!(store.settings().unwrap().selected_board, "DE");
    assert_eq!(
        store.settings().unwrap().update_channel,
        UpdateChannel::Prerelease
    );

    // Reopen: both selections persist.
    let store = Store::open(&path).unwrap();
    assert_eq!(store.settings().unwrap().selected_board, "DE");
    assert_eq!(
        store.settings().unwrap().update_channel,
        UpdateChannel::Prerelease
    );
}

#[test]
fn update_recomputes_chronological_rewatch_and_watch_count() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    let store = Store::open(&path).unwrap();

    let mut first = test_log(
        FilmId::Imdb("tt0137523".into()),
        "Fight Club",
        Venue::Theatre,
    );
    first.watched_at = at("2020-01-01T12:00:00Z");
    let first = store.insert(first).unwrap();
    assert_eq!(first.watch_count, Some(1));

    // A later viewing of the same film.
    let mut second = test_log(
        FilmId::Imdb("tt0137523".into()),
        "Fight Club",
        Venue::Theatre,
    );
    second.watched_at = at("2021-01-01T12:00:00Z");
    let second = store.insert(second).unwrap();
    assert!(second.rewatch);
    assert_eq!(second.watch_count, Some(2));

    // `rewatch` means "not the first viewing in chronological order": the
    // earlier log stays the first viewing even after an edit.
    let mut updated = first.clone();
    updated.notes = Some("edited".into());
    let updated = store.update(updated).unwrap();
    assert!(!updated.rewatch);
    assert_eq!(updated.watch_count, Some(2));
    assert_eq!(updated.notes.as_deref(), Some("edited"));

    // Updating a log to a different film recounts against that film.
    let mut switched = updated;
    switched.film_id = FilmId::Imdb("tt0000001".into());
    let switched = store.update(switched).unwrap();
    assert!(!switched.rewatch);
    assert_eq!(switched.watch_count, Some(1));
}

#[test]
fn insert_ignores_supplied_derived_fields() {
    let store = Store::open_in_memory().unwrap();
    let mut log = test_log(
        FilmId::Imdb("tt0137523".into()),
        "Fight Club",
        Venue::Theatre,
    );
    log.rewatch = true;
    log.watch_count = Some(0);
    let stored = store.insert(log).unwrap();
    assert!(!stored.rewatch);
    assert_eq!(stored.watch_count, Some(1));
}

#[test]
fn update_ignores_supplied_derived_fields() {
    let store = Store::open_in_memory().unwrap();
    let stored = store
        .insert(test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        ))
        .unwrap();
    let mut tampered = stored.clone();
    tampered.rewatch = true;
    tampered.watch_count = Some(0);
    let updated = store.update(tampered).unwrap();
    assert!(!updated.rewatch);
    assert_eq!(updated.watch_count, Some(1));
}

#[test]
fn film_roundtrip_preserves_every_field() {
    let store = Store::open_in_memory().unwrap();
    let film = FilmMetadata {
        film_id: FilmId::Imdb("tt0137523".into()),
        tmdb_id: Some(550),
        imdb_id: Some("tt0137523".into()),
        title: "Fight Club".into(),
        original_title: Some("Fight Club".into()),
        release_date: Some("1999-10-15".into()),
        release_year: Some(1999),
        runtime_minutes: Some(139),
        overview: Some("An insomniac office worker.".into()),
        tagline: Some("Mischief. Mayhem. Soap.".into()),
        original_language: Some("en".into()),
        poster_path: Some("/poster.jpg".into()),
        backdrop_path: Some("/backdrop.jpg".into()),
        vote_average: Some(8.4),
        vote_count: Some(30_000),
        popularity: Some(61.4),
        adult: true,
        genres: vec![Genre {
            id: 18,
            name: "Drama".into(),
        }],
        cast: vec![CastMember {
            id: 819,
            name: "Edward Norton".into(),
            character: Some("Narrator".into()),
            profile_path: Some("/profile.jpg".into()),
            order: 0,
        }],
        certifications: Some(Certifications::new([("us".to_owned(), "R".to_owned())])),
        collection: Some(CollectionRef {
            id: 1,
            name: "Fight Club Collection".into(),
            poster_path: Some("/collection.jpg".into()),
        }),
        favorite: true,
        watchlisted: true,
        metadata_refreshed_at: Some(at("2024-01-02T03:04:05Z")),
    };
    store.upsert_film(&film).unwrap();
    assert_eq!(store.get_film(&film.film_id).unwrap().unwrap(), film);
}

#[test]
fn stats_use_stored_film_metadata() {
    let store = Store::open_in_memory().unwrap();
    let film_id = FilmId::Imdb("tt0000001".into());
    store
        .insert(test_log(film_id.clone(), "Old title", Venue::Home))
        .unwrap();
    let mut film = store.get_film(&film_id).unwrap().unwrap();
    film.title = "New title".into();
    film.genres = vec![Genre {
        id: 18,
        name: "Drama".into(),
    }];
    film.runtime_minutes = Some(120);
    store.upsert_film(&film).unwrap();

    let stats = store.stats().unwrap();
    assert_eq!(stats.distinct_films, 1);
    assert_eq!(stats.viewings_by_genre.get("Drama"), Some(&1));
    assert_eq!(stats.total_runtime_minutes, 120);
}

#[test]
fn stats_recompute_rewatch_after_delete() {
    let store = Store::open_in_memory().unwrap();
    let film_id = FilmId::Imdb("tt0137523".into());
    let mut first = test_log(film_id.clone(), "Fight Club", Venue::Theatre);
    first.watched_at = at("2020-01-01T12:00:00Z");
    let first = store.insert(first).unwrap();
    let mut second = test_log(film_id, "Fight Club", Venue::Theatre);
    second.watched_at = at("2021-01-01T12:00:00Z");
    let second = store.insert(second).unwrap();
    assert_eq!(store.stats().unwrap().rewatches, 1);

    // Deleting the earlier viewing leaves the later document carrying the
    // now-stale `rewatch` projection; stats must recount from `watch_log`.
    assert!(store.delete(first.id).unwrap());
    assert_eq!(store.stats().unwrap().rewatches, 0);
    let remaining = store.get(second.id).unwrap().unwrap();
    assert!(!remaining.rewatch);
    assert_eq!(remaining.watch_count, Some(1));
}

#[test]
fn delete_recounts_remaining() {
    let store = Store::open_in_memory().unwrap();
    let film_id = FilmId::Imdb("tt0137523".into());
    let mut first = test_log(film_id.clone(), "Fight Club", Venue::Theatre);
    first.watched_at = at("2020-01-01T12:00:00Z");
    let first = store.insert(first).unwrap();
    let mut second = test_log(film_id.clone(), "Fight Club", Venue::Theatre);
    second.watched_at = at("2021-01-01T12:00:00Z");
    let second = store.insert(second).unwrap();
    assert!(second.rewatch);

    // Deleting the later viewing makes the remaining one the only viewing.
    assert!(store.delete(second.id).unwrap());
    let remaining = store.get(first.id).unwrap().unwrap();
    assert_eq!(remaining.watch_count, Some(1));
    assert!(!remaining.rewatch);
}

#[test]
fn update_missing_returns_log_not_found() {
    let store = Store::open_in_memory().unwrap();
    let log = test_log(FilmId::Imdb("tt0137523".into()), "Fight Club", Venue::Home);
    let err = store.update(log).unwrap_err();
    assert!(matches!(err, Error::LogNotFound { id: 0 }));
}

#[test]
fn schema_newer_than_build_is_rejected() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");

    // Stamp a schema version this build does not understand.
    {
        let conn = Connection::open(&path).unwrap();
        conn.execute_batch("PRAGMA user_version = 4").unwrap();
    }

    let err = Store::open(&path).unwrap_err();
    assert!(matches!(err, Error::SchemaTooNew { version: 4 }));
}

#[test]
fn migration_v1_preserves_logs_and_builds_films() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("v1.db");

    // Build a v1 database by hand: one JSON document per row, no `films`.
    let mut earlier = test_log(
        FilmId::Imdb("tt0137523".into()),
        "Fight Club",
        Venue::Theatre,
    );
    earlier.watched_at = at("2020-01-01T12:00:00Z");
    earlier.release_year = Some(1999);
    let mut later = earlier.clone();
    later.watched_at = at("2021-01-01T12:00:00Z");
    {
        let conn = Connection::open(&path).unwrap();
        conn.execute_batch(
            "CREATE TABLE watch_log (
                 id INTEGER PRIMARY KEY AUTOINCREMENT,
                 watched_at TEXT NOT NULL,
                 doc TEXT NOT NULL
             );
             CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);
             PRAGMA user_version = 1;",
        )
        .unwrap();
        for log in [&earlier, &later] {
            conn.execute(
                "INSERT INTO watch_log (watched_at, doc) VALUES (?1, ?2)",
                rusqlite::params![
                    log.watched_at.to_string(),
                    serde_json::to_string(log).unwrap()
                ],
            )
            .unwrap();
        }
    }

    let store = Store::open(&path).unwrap();
    let listed = store.list().unwrap();
    assert_eq!(listed.len(), 2);
    let films = store.list_films().unwrap();
    assert_eq!(films.len(), 1);
    assert_eq!(films[0].film.title, "Fight Club");
    assert_eq!(films[0].film.release_year, Some(1999));
    // Logs are ordered most recent first; only the later one is a rewatch.
    assert!(listed[0].rewatch);
    assert!(!listed[1].rewatch);
    assert_eq!(listed[0].watch_count, Some(2));

    let version: i64 = Connection::open(&path)
        .unwrap()
        .query_row("PRAGMA user_version", [], |row| row.get(0))
        .unwrap();
    assert_eq!(version, 3);
}

#[test]
fn migration_v2_drops_tags() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("v2.db");
    drop(Store::open(&path).unwrap());

    {
        let conn = Connection::open(&path).unwrap();
        conn.execute_batch(
            "ALTER TABLE films ADD COLUMN tags TEXT NOT NULL DEFAULT '[]';
             PRAGMA user_version = 2;",
        )
        .unwrap();
    }

    let store = Store::open(&path).unwrap();
    drop(store);

    let conn = Connection::open(&path).unwrap();
    let has_tags: bool = conn
        .prepare("PRAGMA table_info(films)")
        .unwrap()
        .query_map([], |row| row.get::<_, String>(1))
        .unwrap()
        .any(|name| name.unwrap() == "tags");
    assert!(!has_tags);
    let version: i64 = conn
        .query_row("PRAGMA user_version", [], |row| row.get(0))
        .unwrap();
    assert_eq!(version, 3);
}

#[test]
fn migration_backs_up_older_schema_and_keeps_last_three() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    {
        let store = Store::open(&path).unwrap();
        store
            .insert(test_log(
                FilmId::Imdb("tt0137523".into()),
                "Fight Club",
                Venue::Home,
            ))
            .unwrap();
    }
    {
        let conn = Connection::open(&path).unwrap();
        conn.execute_batch(
            "ALTER TABLE films ADD COLUMN tags TEXT NOT NULL DEFAULT '[]';
             PRAGMA user_version = 2;",
        )
        .unwrap();
    }
    for index in 1..=4 {
        std::fs::write(
            dir.path().join(format!("watch_log.db.bak-v2-000{index}")),
            b"older backup",
        )
        .unwrap();
    }

    let store = Store::open(&path).unwrap();
    assert_eq!(store.list().unwrap().len(), 1);
    drop(store);

    let mut backups: Vec<PathBuf> = std::fs::read_dir(dir.path())
        .unwrap()
        .map(|entry| entry.unwrap().path())
        .filter(|entry| {
            entry
                .file_name()
                .and_then(|name| name.to_str())
                .is_some_and(|name| name.starts_with("watch_log.db.bak-v2-"))
        })
        .collect();
    backups.sort();
    assert_eq!(backups.len(), 3);
    let newest = backups.last().unwrap();
    let backup = Connection::open(newest).unwrap();
    let backup_version: i64 = backup
        .query_row("PRAGMA user_version", [], |row| row.get(0))
        .unwrap();
    assert_eq!(backup_version, 2);
    let has_tags: bool = backup
        .prepare("PRAGMA table_info(films)")
        .unwrap()
        .query_map([], |row| row.get::<_, String>(1))
        .unwrap()
        .any(|name| name.unwrap() == "tags");
    assert!(has_tags, "backup should be the pre-migration schema");
    let logged: i64 = backup
        .query_row("SELECT COUNT(*) FROM watch_log", [], |row| row.get(0))
        .unwrap();
    assert_eq!(logged, 1);
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        let mode = std::fs::metadata(newest).unwrap().permissions().mode();
        assert_eq!(mode & 0o777, 0o600);
    }

    drop(Store::open(&path).unwrap());
    let backup_count = std::fs::read_dir(dir.path())
        .unwrap()
        .filter(|entry| {
            entry
                .as_ref()
                .unwrap()
                .file_name()
                .to_str()
                .is_some_and(|name| name.starts_with("watch_log.db.bak-v2-"))
        })
        .count();
    assert_eq!(backup_count, 3);
}

#[test]
fn failed_migration_keeps_backup_and_reports_its_path() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("v1_bad.db");
    {
        let conn = Connection::open(&path).unwrap();
        conn.execute_batch(
            "CREATE TABLE watch_log (
                 id INTEGER PRIMARY KEY AUTOINCREMENT,
                 watched_at TEXT NOT NULL,
                 doc TEXT NOT NULL
             );
             CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);
             PRAGMA user_version = 1;",
        )
        .unwrap();
        conn.execute(
            "INSERT INTO watch_log (watched_at, doc) VALUES (?1, ?2)",
            rusqlite::params!["2020-01-01T12:00:00Z", "not-json"],
        )
        .unwrap();
    }

    let err = Store::open(&path).unwrap_err();
    let (backup, detail) = match err {
        Error::MigrationFailed { backup, detail } => (backup, detail),
        other => panic!("expected MigrationFailed, got {other:?}"),
    };
    assert!(backup.is_file());
    assert!(detail.contains("stored log"), "detail: {detail}");
    let backup_conn = Connection::open(&backup).unwrap();
    let backup_version: i64 = backup_conn
        .query_row("PRAGMA user_version", [], |row| row.get(0))
        .unwrap();
    assert_eq!(backup_version, 1);
    let rows: i64 = backup_conn
        .query_row("SELECT COUNT(*) FROM watch_log", [], |row| row.get(0))
        .unwrap();
    assert_eq!(rows, 1);
    let original_version: i64 = Connection::open(&path)
        .unwrap()
        .query_row("PRAGMA user_version", [], |row| row.get(0))
        .unwrap();
    assert_eq!(original_version, 1);
}

#[test]
fn import_rejects_invalid_file_and_keeps_current_data() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    let junk = dir.path().join("junk.db");
    std::fs::write(&junk, b"not a database").unwrap();

    let mut store = Store::open(&path).unwrap();
    store
        .insert(test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        ))
        .unwrap();
    let err = store.import_from(&junk).unwrap_err();
    assert!(matches!(err, Error::InvalidImport { .. }));
    assert_eq!(store.list().unwrap().len(), 1);
}

#[test]
fn import_rejects_wrong_schema_even_with_current_version() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    let source = dir.path().join("unrelated.db");
    {
        let conn = Connection::open(&source).unwrap();
        conn.execute_batch(
            "CREATE TABLE unrelated (value TEXT NOT NULL);
             INSERT INTO unrelated (value) VALUES ('not a film log');
             PRAGMA user_version = 3;",
        )
        .unwrap();
    }
    let mut store = Store::open(&path).unwrap();
    store
        .insert(test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        ))
        .unwrap();

    let err = store.import_from(&source).unwrap_err();
    assert!(matches!(err, Error::InvalidImport { .. }), "{err:?}");
    assert_eq!(store.list().unwrap().len(), 1);
    assert_eq!(store.list().unwrap()[0].title, "Fight Club");
}

#[test]
fn import_rejects_old_schema_with_corrupt_log_and_keeps_live_data() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    let source = dir.path().join("v1_corrupt.db");
    {
        let conn = Connection::open(&source).unwrap();
        conn.execute_batch(
            "CREATE TABLE watch_log (
                 id INTEGER PRIMARY KEY AUTOINCREMENT,
                 watched_at TEXT NOT NULL,
                 doc TEXT NOT NULL
             );
             CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);
             PRAGMA user_version = 1;",
        )
        .unwrap();
        conn.execute(
            "INSERT INTO watch_log (watched_at, doc) VALUES (?1, ?2)",
            rusqlite::params!["2020-01-01T12:00:00Z", "not-json"],
        )
        .unwrap();
    }
    let mut store = Store::open(&path).unwrap();
    let live = store
        .insert(test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        ))
        .unwrap();

    let err = store.import_from(&source).unwrap_err();
    assert!(matches!(err, Error::InvalidImport { .. }), "{err:?}");
    let listed = store.list().unwrap();
    assert_eq!(listed, vec![live]);
}

#[test]
fn import_rejects_foreign_key_violations() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    let source = dir.path().join("v3_bad_fk.db");
    {
        let conn = Connection::open(&source).unwrap();
        conn.execute_batch(
            "PRAGMA foreign_keys = OFF;
             CREATE TABLE films (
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
             CREATE TABLE watch_log (
                 id INTEGER PRIMARY KEY AUTOINCREMENT,
                 film_id TEXT NOT NULL REFERENCES films(film_id) ON DELETE CASCADE,
                 watched_at_ms INTEGER NOT NULL,
                 doc TEXT NOT NULL
             );
             CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);
             PRAGMA user_version = 3;",
        )
        .unwrap();
        let log = test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        );
        conn.execute(
            "INSERT INTO watch_log (film_id, watched_at_ms, doc) VALUES (?1, ?2, ?3)",
            rusqlite::params![
                log.film_id.key(),
                log.watched_at.as_millisecond(),
                serde_json::to_string(&log).unwrap()
            ],
        )
        .unwrap();
    }
    let mut store = Store::open(&path).unwrap();
    store
        .insert(test_log(
            FilmId::Imdb("tt0000001".into()),
            "Live Film",
            Venue::Home,
        ))
        .unwrap();

    let err = store.import_from(&source).unwrap_err();
    assert!(matches!(err, Error::InvalidImport { .. }), "{err:?}");
    assert_eq!(store.list().unwrap().len(), 1);
    assert_eq!(store.list().unwrap()[0].title, "Live Film");
}

#[test]
fn import_migrates_valid_old_schema_after_validation() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    let source = dir.path().join("v2_valid.db");
    drop(Store::open(&source).unwrap());
    {
        let conn = Connection::open(&source).unwrap();
        conn.execute_batch(
            "ALTER TABLE films ADD COLUMN tags TEXT NOT NULL DEFAULT '[]';
             PRAGMA user_version = 2;",
        )
        .unwrap();
    }
    let mut store = Store::open(&path).unwrap();
    store.import_from(&source).unwrap();
    assert_eq!(store.list().unwrap().len(), 0);
    let version: i64 = Connection::open(&path)
        .unwrap()
        .query_row("PRAGMA user_version", [], |row| row.get(0))
        .unwrap();
    assert_eq!(version, 3);
}

#[test]
fn v2_migration_is_idempotent_if_tags_were_already_dropped() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("v2_no_tags.db");
    drop(Store::open(&path).unwrap());
    {
        let conn = Connection::open(&path).unwrap();
        conn.execute_batch("PRAGMA user_version = 2;").unwrap();
    }
    let store = Store::open(&path).unwrap();
    assert_eq!(store.list().unwrap().len(), 0);
    let version: i64 = Connection::open(&path)
        .unwrap()
        .query_row("PRAGMA user_version", [], |row| row.get(0))
        .unwrap();
    assert_eq!(version, 3);
}

#[test]
fn export_backup_opens_independently() {
    let dir = tempfile::tempdir().unwrap();
    let path = dir.path().join("watch_log.db");
    let exported = dir.path().join("exported.db");
    let store = Store::open(&path).unwrap();
    let stored = store
        .insert(test_log(
            FilmId::Imdb("tt0137523".into()),
            "Fight Club",
            Venue::Theatre,
        ))
        .unwrap();
    store.export_to(&exported).unwrap();

    let reopened = Store::open(&exported).unwrap();
    assert_eq!(reopened.list().unwrap(), vec![stored]);
    assert_eq!(reopened.list_films().unwrap().len(), 1);
}

#[test]
fn film_upsert_preserves_user_state() {
    let store = Store::open_in_memory().unwrap();
    let film_id = FilmId::Imdb("tt0137523".into());
    store
        .insert(test_log(film_id.clone(), "Fight Club", Venue::Theatre))
        .unwrap();
    store.set_favorite(&film_id, true).unwrap();

    let mut film: FilmMetadata = store.get_film(&film_id).unwrap().unwrap();
    film.title = "Fight Club (Remastered)".into();
    film.metadata_refreshed_at = Some(jiff::Timestamp::now());
    store.upsert_film(&film).unwrap();

    let refreshed = store.get_film(&film_id).unwrap().unwrap();
    assert_eq!(refreshed.title, "Fight Club (Remastered)");
    assert!(refreshed.favorite);
}
