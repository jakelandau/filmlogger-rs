package ca.jakelandau.filmlogger.desktop

import ca.jakelandau.filmlogger.platform
import java.io.File
import java.time.Instant

/**
 * Apply the Skiko renderer override before Compose initializes.
 *
 * Read from `FILMLOGGER_RENDER_API` or `render-api.txt` in the app cache
 * directory. When neither is set, Windows with fractional display scaling
 * (125%, 150%) uses OpenGL: the Direct3D backend softens the client area at
 * those scales, while OpenGL draws 1:1. Integer scaling and other platforms
 * keep Skiko's default. Skiko falls back to software if OpenGL cannot start,
 * and the override file can force `DIRECT3D` back on.
 */
internal fun applyRendererOverride() {
    val configured = System.getenv("FILMLOGGER_RENDER_API")
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?: runCatching {
            File(platform().cacheDirectory, "render-api.txt").readText().trim()
        }.getOrNull()?.takeIf(String::isNotEmpty)
    val renderer = chooseRenderer(
        configured = configured,
        osName = System.getProperty("os.name"),
        screenScale = screenScale(),
    ) ?: return
    System.setProperty("skiko.renderApi", renderer)
}

/** Pick the Skiko renderer for [configured], falling back to the platform default. */
internal fun chooseRenderer(configured: String?, osName: String, screenScale: Double): String? {
    if (configured != null) return configured.uppercase()
    val windows = osName.startsWith("Windows")
    val fractional = kotlin.math.abs(screenScale - kotlin.math.round(screenScale)) > 0.01
    return if (windows && screenScale > 1.01 && fractional) "OPENGL" else null
}

private fun screenScale(): Double = runCatching {
    java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
        .defaultScreenDevice.defaultConfiguration.defaultTransform.scaleX
}.getOrDefault(1.0)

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
        try {
            val log = File(platform().cacheDirectory, "desktop-crash.log")
            if (log.length() > 256 * 1024) log.writeText("")
            log.appendText(
                buildString {
                    append(Instant.now()).append(" thread=").append(thread.name).append('\n')
                    append(throwable.stackTraceToString())
                    append('\n')
                },
            )
        } catch (_: Exception) {
            // Crash logging is best-effort; still forward to the previous handler.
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