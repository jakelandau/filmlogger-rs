package ca.jakelandau.filmlogger.ui

import androidx.compose.runtime.Composable
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun rememberDatabaseFilePicker(): DatabaseFilePicker = DatabaseFilePicker(
    chooseExport = {
        val dialog = FileDialog(null as Frame?, "Export database", FileDialog.SAVE).apply {
            file = "film-logger.db"
            isVisible = true
        }
        dialog.file?.let { ExportFile(File(dialog.directory, it)) }
    },
    chooseImport = {
        val dialog = FileDialog(null as Frame?, "Import database", FileDialog.LOAD).apply {
            isVisible = true
        }
        dialog.file?.let { File(dialog.directory, it) }
    },
)

private class ExportFile(private val target: File) : ExportDestination {
    override suspend fun write(source: File) {
        source.copyTo(target, overwrite = true)
    }
}
