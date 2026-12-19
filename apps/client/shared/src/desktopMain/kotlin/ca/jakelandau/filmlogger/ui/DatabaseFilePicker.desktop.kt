package ca.jakelandau.filmlogger.ui

import androidx.compose.runtime.Composable
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Desktop database picker.
 *
 * Uses Swing's [JFileChooser] rather than AWT's `FileDialog` (JetBrains #2249).
 *
 * The dialog must also run off the Compose dispatcher. `showOpenDialog` blocks
 * its calling thread while the modal dialog pumps its own event loop, and
 * blocking a Compose coroutine's dispatcher that way makes Compose throw
 * "Fatal exception in coroutines machinery" (the crash was intermittent
 * because it depends on a frame being in flight). The caller suspends on
 * [Dispatchers.IO] while the dialog is posted to the AWT event dispatch thread
 * with [SwingUtilities.invokeLater].
 */
@Composable
actual fun rememberDatabaseFilePicker(): DatabaseFilePicker = DatabaseFilePicker(
    chooseExport = {
        withContext(Dispatchers.IO) {
            onSwingThread {
                val chooser = databaseChooser("Export database")
                chooser.selectedFile = File("film-logger.db")
                if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                    chooser.selectedFile?.let { ExportFile(it) }
                } else {
                    null
                }
            }
        }
    },
    chooseImport = {
        withContext(Dispatchers.IO) {
            onSwingThread {
                val chooser = databaseChooser("Import database")
                val downloads = File(System.getProperty("user.home"), "Downloads")
                if (downloads.isDirectory) chooser.currentDirectory = downloads
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    chooser.selectedFile?.let { ImportSource(it) }
                } else {
                    null
                }
            }
        }
    },
)

private fun databaseChooser(title: String) = JFileChooser().apply {
    dialogTitle = title
    fileSelectionMode = JFileChooser.FILES_ONLY
    fileFilter = FileNameExtensionFilter("FilmLogger database (*.db)", "db")
}

/**
 * Show a modal Swing dialog on the event dispatch thread and return its result.
 *
 * Never use `invokeAndWait` for this from a coroutine: the modal event loop
 * blocks the Compose dispatcher until the user closes the dialog, which trips
 * Compose's fatal-coroutine watchdog. Post the dialog and wait on the calling
 * background thread instead.
 */
private fun <T> onSwingThread(block: () -> T): T {
    val result = AtomicReference<Result<T>>()
    val done = CountDownLatch(1)
    SwingUtilities.invokeLater {
        result.set(runCatching(block))
        done.countDown()
    }
    done.await()
    return result.get().getOrThrow()
}

private class ExportFile(private val target: File) : ExportDestination {
    override suspend fun write(source: File) {
        withContext(Dispatchers.IO) { source.copyTo(target, overwrite = true) }
    }
}
