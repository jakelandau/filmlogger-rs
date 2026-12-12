package ca.jakelandau.filmlogger

import java.awt.Desktop
import java.io.File
import java.io.InputStream
import java.net.URI

actual fun platform(): Platform = DesktopPlatformImpl

private object DesktopPlatformImpl : Platform {
    private val isWindows = System.getProperty("os.name").startsWith("Windows")
    private val home = System.getProperty("user.home")

    private val configDirectory: File
        get() {
            val base = if (isWindows) {
                File(System.getenv("APPDATA") ?: File(home, "AppData/Roaming").path)
            } else {
                File(System.getenv("XDG_CONFIG_HOME") ?: File(home, ".config").path)
            }
            return File(base, "ca.jakelandau.filmlogger").apply { mkdirs() }
        }

    override val name: String
        get() = "Desktop ${System.getProperty("os.name")} ${System.getProperty("os.arch")}"

    override val databasePath: String
        get() = File(configDirectory, "watch_log.db").absolutePath

    override val cacheDirectory: File
        get() {
            val base = if (isWindows) {
                File(System.getenv("LOCALAPPDATA") ?: File(home, "AppData/Local").path)
            } else {
                File(System.getenv("XDG_CACHE_HOME") ?: File(home, ".cache").path)
            }
            return File(base, "ca.jakelandau.filmlogger").apply { mkdirs() }
        }

    override fun openAsset(path: String): InputStream =
        DesktopPlatformImpl::class.java.classLoader
            ?.getResourceAsStream("assets/$path")
            ?: error("missing bundled asset: $path")

    override fun openUrl(url: String) {
        try {
            Desktop.getDesktop().browse(URI(url))
        } catch (_: Exception) {
            // No browser integration available; the link is non-critical.
        }
    }
}
