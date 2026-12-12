package ca.jakelandau.filmlogger.ui

import androidx.compose.runtime.Composable
import java.io.File

/** A user-chosen destination for an exported database. */
interface ExportDestination {
    /** Copy [source] to the destination the user selected. */
    suspend fun write(source: File)
}

/**
 * Host file dialogs for database export and import.
 *
 * [chooseExport] returns null when the user cancels; otherwise the caller
 * writes to its own temporary file and passes it to [ExportDestination.write].
 * [chooseImport] returns a local file containing the selected database.
 */
class DatabaseFilePicker(
    val chooseExport: suspend () -> ExportDestination?,
    val chooseImport: suspend () -> File?,
)

/** Remember the host's database file dialogs. */
@Composable
expect fun rememberDatabaseFilePicker(): DatabaseFilePicker
