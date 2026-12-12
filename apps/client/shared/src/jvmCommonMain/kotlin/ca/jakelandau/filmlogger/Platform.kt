package ca.jakelandau.filmlogger

import java.io.File
import java.io.InputStream

/**
 * Host services the shared UI cannot provide itself.
 *
 * Android and desktop each install one implementation. Keep this small and
 * presentation-oriented: everything else (domain rules, storage, statistics)
 * stays in the Rust core.
 */
interface Platform {
    /** A human-readable platform label, used for diagnostics. */
    val name: String

    /** Absolute path of the SQLite database. */
    val databasePath: String

    /** A writable directory for temporary exports and extracted assets. */
    val cacheDirectory: File

    /** Open a bundled asset (for example `cert-icons/flags/us.svg`). */
    fun openAsset(path: String): InputStream

    /** Open [url] in the user's browser. */
    fun openUrl(url: String)
}

/** The host platform for this process. */
expect fun platform(): Platform
