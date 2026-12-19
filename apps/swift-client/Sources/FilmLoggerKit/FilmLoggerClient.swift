import Foundation
@_exported import FilmLoggerFFI

/// Async, serial-queue wrapper around the blocking UniFFI `Logger` facade.
///
/// The Rust facade and SQLite are synchronous. Every call runs on a private
/// serial queue so a future SwiftUI client never blocks the main actor or the
/// cooperative thread pool, matching the Kotlin client's `Dispatchers.IO`
/// boundary.
public final class FilmLoggerClient: @unchecked Sendable {
    private let logger: FilmLoggerFFI.Logger
    private let queue: DispatchQueue

    /// Open the database at `databasePath` using the TMDB key compiled into
    /// the linked Rust library.
    ///
    /// This initializer performs blocking SQLite work on the calling thread.
    /// Prefer the async ``open(databasePath:)`` factory from UI code.
    public init(databasePath: String) throws {
        logger = try FilmLoggerFFI.Logger.open(path: databasePath)
        queue = DispatchQueue(
            label: "ca.jakelandau.filmlogger.core",
            qos: .userInitiated
        )
    }

    /// Open (or create) `watch_log.db` inside `directory`.
    ///
    /// This initializer performs blocking directory and SQLite work on the
    /// calling thread. Prefer ``open(directory:filename:)`` from UI code.
    public convenience init(directory: URL, filename: String = "watch_log.db") throws {
        try FileManager.default.createDirectory(
            at: directory,
            withIntermediateDirectories: true
        )
        try self.init(databasePath: directory.appendingPathComponent(filename).path)
    }

    /// Open a client off the caller's actor/thread (including the main actor).
    public static func open(databasePath: String) async throws -> FilmLoggerClient {
        try await withCheckedThrowingContinuation { continuation in
            DispatchQueue(
                label: "ca.jakelandau.filmlogger.open",
                qos: .userInitiated
            ).async {
                do {
                    continuation.resume(
                        returning: try FilmLoggerClient(databasePath: databasePath)
                    )
                } catch {
                    continuation.resume(throwing: error)
                }
            }
        }
    }

    /// Open (or create) `watch_log.db` inside `directory` off the caller's actor.
    public static func open(
        directory: URL,
        filename: String = "watch_log.db"
    ) async throws -> FilmLoggerClient {
        try await Task.detached(priority: .userInitiated) {
            try FileManager.default.createDirectory(
                at: directory,
                withIntermediateDirectories: true
            )
            return try FilmLoggerClient(
                databasePath: directory.appendingPathComponent(filename).path
            )
        }.value
    }

    private func perform<T>(_ work: @escaping @Sendable () -> T) async -> T {
        await withCheckedContinuation { continuation in
            queue.async {
                continuation.resume(returning: work())
            }
        }
    }

    private func performThrowing<T>(
        _ work: @escaping @Sendable () throws -> T
    ) async throws -> T {
        try await withCheckedThrowingContinuation { continuation in
            queue.async {
                do {
                    continuation.resume(returning: try work())
                } catch {
                    continuation.resume(throwing: error)
                }
            }
        }
    }

    public func formatCatalog() async -> FormatCatalog {
        let logger = self.logger
        return await perform { logger.formatCatalog() }
    }

    public func ratingBoards() async -> [RatingBoard] {
        let logger = self.logger
        return await perform { logger.ratingBoards() }
    }

    public func logs() async throws -> [WatchLog] {
        let logger = self.logger
        return try await performThrowing { try logger.list() }
    }

    /// One consistent refresh payload: logs, films, all-time stats, settings,
    /// and rating boards.
    public func snapshot() async throws -> AppSnapshot {
        let logger = self.logger
        return try await performThrowing { try logger.snapshot() }
    }

    public func films() async throws -> [FilmListEntry] {
        let logger = self.logger
        return try await performThrowing { try logger.films() }
    }

    public func filmPage(for filmID: FilmId) async throws -> FilmPage {
        let logger = self.logger
        return try await performThrowing { try logger.filmPage(filmId: filmID) }
    }

    public func stats(scope: StatsScope = .allTime) async throws -> Stats {
        let logger = self.logger
        return try await performThrowing {
            switch scope {
            case .allTime:
                return try logger.stats()
            default:
                return try logger.statsFor(scope: scope)
            }
        }
    }

    public func settings() async throws -> Settings {
        let logger = self.logger
        return try await performThrowing { try logger.settings() }
    }

    public func setSelectedBoard(_ board: String) async throws {
        let logger = self.logger
        try await performThrowing { try logger.setSelectedBoard(board: board) }
    }

    public func setUpdateChannel(_ channel: UpdateChannel) async throws {
        let logger = self.logger
        try await performThrowing { try logger.setUpdateChannel(channel: channel) }
    }

    public func logFilm(
        filmID: FilmId,
        venue: Venue,
        format: Format,
        details: NewLogDetails = .empty
    ) async throws -> WatchLog {
        let logger = self.logger
        return try await performThrowing {
            try logger.logFilm(
                filmId: filmID,
                venue: venue,
                format: format,
                details: details
            )
        }
    }

    public func updateLog(_ log: WatchLog) async throws -> WatchLog {
        let logger = self.logger
        return try await performThrowing { try logger.update(log: log) }
    }

    public func deleteLog(id: Int64) async throws -> Bool {
        let logger = self.logger
        return try await performThrowing { try logger.delete(id: id) }
    }

    public func setFavorite(filmID: FilmId, favorite: Bool) async throws -> FilmMetadata {
        let logger = self.logger
        return try await performThrowing {
            try logger.setFavorite(filmId: filmID, favorite: favorite)
        }
    }

    public func setWatchlisted(
        filmID: FilmId,
        watchlisted: Bool
    ) async throws -> FilmMetadata {
        let logger = self.logger
        return try await performThrowing {
            try logger.setWatchlisted(filmId: filmID, watchlisted: watchlisted)
        }
    }

    public func exportDatabase(to path: String) async throws {
        let logger = self.logger
        try await performThrowing { try logger.exportTo(dest: path) }
    }

    public func importDatabase(from path: String) async throws {
        let logger = self.logger
        try await performThrowing { try logger.importFrom(src: path) }
    }
}

public extension NewLogDetails {
    /// No explicit timestamp, zone, notes, or rating; the core uses the current
    /// time and leaves the optional fields empty.
    static var empty: NewLogDetails {
        NewLogDetails(watchedAt: nil, timezone: nil, notes: nil, rating: nil)
    }
}
