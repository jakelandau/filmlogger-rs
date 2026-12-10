package ca.jakelandau.filmlogger

import java.io.File

actual fun platformName(): String =
    "Desktop ${System.getProperty("os.name")} ${System.getProperty("os.arch")}"

actual fun databasePath(): String {
    val home = System.getProperty("user.home")
    val base = if (System.getProperty("os.name").startsWith("Windows")) {
        File(System.getenv("APPDATA") ?: File(home, "AppData/Roaming").path, "ca.jakelandau.filmlogger")
    } else {
        File(System.getenv("XDG_CONFIG_HOME") ?: File(home, ".config").path, "ca.jakelandau.filmlogger")
    }
    base.mkdirs()
    return File(base, "watch_log.db").absolutePath
}
