package ca.jakelandau.filmlogger.ui

import androidx.compose.runtime.Composable
import java.io.File

/** A user-chosen destination for an exported database. */
interface ExportDestination {
    /** Copy [source] to the destination the user selected. */
    suspend fun write(source: File)
}

/**
 * A local file containing the database selected for import.
 *
 * Android copies the content URI into the app cache, so callers must [close]
 * the source after importing or cancelling. Desktop returns the user's file
 * directly and closing is a no-op.
 */
class ImportSource(
    val file: File,
    private val onClose: () -> Unit = {},
) {
    fun close() {
        onClose()
    }
}

/**
 * Host file dialogs for database export and import.
 *
 * [chooseExport] returns null when the user cancels; otherwise the caller
 * writes to its own temporary file and passes it to [ExportDestination.write].
 * [chooseImport] returns a local import source that the caller must close.
 */
class DatabaseFilePicker(
    val chooseExport: suspend () -> ExportDestination?,
    val chooseImport: suspend () -> ImportSource?,
)

/** Remember the host's database file dialogs. */
@Composable
expect fun rememberDatabaseFilePicker(): DatabaseFilePicker
