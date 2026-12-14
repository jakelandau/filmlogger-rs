package ca.jakelandau.filmlogger.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import ca.jakelandau.filmlogger.App
import java.io.File
import javax.imageio.ImageIO

private val isWindows = System.getProperty("os.name").startsWith("Windows")

fun main() {
    installCrashHandler()
    applyRendererOverride()
    // Packaged builds: JNA loads the cdylib from the app resources directory.
    // Dev runs set jna.library.path directly in Gradle.
    System.getProperty("compose.application.resources.dir")?.let { resourcesDir ->
        System.setProperty("jna.library.path", File(resourcesDir, "native").absolutePath)
    }
    val iconPath =
        if (isWindows) "icons/filmlogger-windows.png" else "icons/filmlogger-linux.png"
    application {
        val icon = remember(iconPath) {
            val stream = object {}.javaClass.getResourceAsStream("/$iconPath")
                ?: error("missing desktop icon: $iconPath")
            BitmapPainter(ImageIO.read(stream).toComposeImageBitmap())
        }
        Window(
            onCloseRequest = ::exitApplication,
            state = rememberWindowState(size = DpSize(960.dp, 640.dp)),
            title = "FilmLogger",
            icon = icon,
        ) {
            val density = LocalDensity.current.density
            LaunchedEffect(Unit) {
                // Read the size after the window has applied its state.
                withFrameNanos { }
                withFrameNanos { }
                recordDesktopDiagnostics(
                    density = density,
                    windowWidth = window.width,
                    windowHeight = window.height,
                    awtScale = runCatching {
                        window.graphicsConfiguration.defaultTransform.scaleX.toFloat()
                    }.getOrDefault(-1f),
                )
            }
            App()
        }
    }
}
