package ca.jakelandau.filmlogger.desktop

import ca.jakelandau.filmlogger.platform
import java.io.File
import java.time.Instant

/**
 * Apply the optional Skiko renderer override before Compose initializes.
 *
 * Read from `FILMLOGGER_RENDER_API` or `render-api.txt` in the app cache
 * directory. Used to test `OPENGL`, `DIRECT3D`, and `SOFTWARE` when the window
 * looks soft on a scaled Windows display.
 */
internal fun applyRendererOverride() {
    val configured = System.getenv("FILMLOGGER_RENDER_API")
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?: runCatching {
            File(platform().cacheDirectory, "render-api.txt").readText().trim()
        }.getOrNull()?.takeIf(String::isNotEmpty)
    if (configured != null) {
        System.setProperty("skiko.renderApi", configured.uppercase())
    }
}

/**
 * Log uncaught exceptions to `desktop-crash.log` in the cache directory.
 *
 * Compose reports some UI failures, including a blocked coroutine dispatcher,
 * through the uncaught-exception handler rather than a JVM fatal error. The
 * working directory is often the read-only install directory, so without this
 * the app can close with no record of why.
 */
internal fun installCrashHandler() {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching {
            val log = File(platform().cacheDirectory, "desktop-crash.log")
            if (log.length() > 256 * 1024) log.writeText("")
            log.appendText(
                buildString {
                    append(Instant.now()).append(" thread=").append(thread.name).append('\n')
                    append(throwable.stackTraceToString())
                    append('\n')
                },
            )
        }
        previous?.uncaughtException(thread, throwable)
    }
}

/**
 * Append one line describing the rendering setup.
 *
 * The log stays in the per-user cache directory next to `render-api.txt`, so a
 * scaled-display problem can be diagnosed without a debugger. It contains no
 * user data.
 */
internal fun recordDesktopDiagnostics(
    density: Float,
    windowWidth: Int,
    windowHeight: Int,
    awtScale: Float,
) {
    val log = File(platform().cacheDirectory, "desktop-diagnostics.log")
    val line = buildString {
        append(Instant.now())
        append(" os=").append(System.getProperty("os.name"))
        append(" osVersion=").append(System.getProperty("os.version"))
        append(" java=").append(System.getProperty("java.version"))
        append(" density=").append(density)
        append(" windowPx=").append(windowWidth).append('x').append(windowHeight)
        append(" awtScale=").append(awtScale)
        append(" renderApi=").append(System.getProperty("skiko.renderApi") ?: "default")
        append('\n')
    }
    try {
        if (log.length() > 128 * 1024) log.writeText("")
        log.appendText(line)
    } catch (_: java.io.IOException) {
        // Diagnostics are best-effort; a read-only cache directory is not fatal.
    }
}