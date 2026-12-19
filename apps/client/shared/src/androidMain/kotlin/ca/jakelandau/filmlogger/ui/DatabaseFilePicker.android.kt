package ca.jakelandau.filmlogger.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

@Composable
actual fun rememberDatabaseFilePicker(): DatabaseFilePicker {
    val context = LocalContext.current
    var exportContinuation by remember {
        mutableStateOf<kotlinx.coroutines.CancellableContinuation<Uri?>?>(null)
    }
    var importContinuation by remember {
        mutableStateOf<kotlinx.coroutines.CancellableContinuation<Uri?>?>(null)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        exportContinuation?.let { continuation ->
            exportContinuation = null
            continuation.resume(uri)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        importContinuation?.let { continuation ->
            importContinuation = null
            continuation.resume(uri)
        }
    }

    return DatabaseFilePicker(
        chooseExport = {
            val uri = suspendCancellableCoroutine<Uri?> { continuation ->
                exportContinuation = continuation
                exportLauncher.launch("film-logger.db")
            }
            uri?.let { AndroidExportDestination(context, it) }
        },
        chooseImport = {
            val uri = suspendCancellableCoroutine<Uri?> { continuation ->
                importContinuation = continuation
                importLauncher.launch(arrayOf("*/*"))
            }
            uri?.let {
                withContext(Dispatchers.IO) {
                    val file = File(
                        context.cacheDir,
                        "film-logger-import-${java.util.UUID.randomUUID()}.db",
                    )
                    try {
                        context.contentResolver.openInputStream(it)?.use { input ->
                            file.outputStream().use { output -> input.copyTo(output) }
                        } ?: error("Cannot open the selected file")
                    } catch (t: Throwable) {
                        file.delete()
                        throw t
                    }
                    ImportSource(file) { file.delete() }
                }
            }
        },
    )
}

private class AndroidExportDestination(
    private val context: Context,
    private val uri: Uri,
) : ExportDestination {
    override suspend fun write(source: File) {
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            } ?: error("Cannot write the selected file")
        }
    }
}
