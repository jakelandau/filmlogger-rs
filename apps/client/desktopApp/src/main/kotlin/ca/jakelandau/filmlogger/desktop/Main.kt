package ca.jakelandau.filmlogger.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import ca.jakelandau.filmlogger.App
import java.io.File

fun main() {
    // Packaged builds: JNA loads the cdylib from the app resources directory.
    // Dev runs set jna.library.path directly in Gradle.
    System.getProperty("compose.application.resources.dir")?.let { resourcesDir ->
        System.setProperty("jna.library.path", File(resourcesDir, "native").absolutePath)
    }
    application {
        Window(
            onCloseRequest = ::exitApplication,
            state = rememberWindowState(size = DpSize(960.dp, 640.dp)),
            title = "FilmLogger",
        ) {
            App()
        }
    }
}
