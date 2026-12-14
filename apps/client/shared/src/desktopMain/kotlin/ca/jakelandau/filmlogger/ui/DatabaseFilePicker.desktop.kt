package ca.jakelandau.filmlogger.ui

import androidx.compose.runtime.Composable
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter

/**
 * Desktop database picker.
 *
 * Uses Swing's [JFileChooser] rather than AWT's `FileDialog`. Compose Desktop
 * has a history of native AWT dialog crashes (JetBrains #2249), and a
 * database import/export must never take the whole process down.
 */
@Composable
actual fun rememberDatabaseFilePicker(): DatabaseFilePicker = DatabaseFilePicker(
    chooseExport = {
        onEdt {
            val chooser = databaseChooser("Export database")
            chooser.selectedFile = File("film-logger.db")
            if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFile?.let { ExportFile(it) }
            } else {
                null
            }
        }
    },
    chooseImport = {
        onEdt {
            val chooser = databaseChooser("Import database")
            val downloads = File(System.getProperty("user.home"), "Downloads")
            if (downloads.isDirectory) chooser.currentDirectory = downloads
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFile
            } else {
                null
            }
        }
    },
)

private fun databaseChooser(title: String) = JFileChooser().apply {
    dialogTitle = title
    fileSelectionMode = JFileChooser.FILES_ONLY
    fileFilter = FileNameExtensionFilter("FilmLogger database (*.db)", "db")
}

/** Show a modal Swing dialog on the event dispatch thread, wherever we start. */
private fun <T> onEdt(block: () -> T): T {
    if (SwingUtilities.isEventDispatchThread()) return block()
    val result = AtomicReference<Result<T>>()
    SwingUtilities.invokeAndWait { result.set(runCatching(block)) }
    return result.get().getOrThrow()
}

private class ExportFile(private val target: File) : ExportDestination {
    override suspend fun write(source: File) {
        source.copyTo(target, overwrite = true)
    }
}
