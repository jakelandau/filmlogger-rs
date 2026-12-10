package ca.jakelandau.filmlogger

import android.content.Context
import java.io.File

/** Set once by `MainActivity`; platform code reads the app data directory here. */
object AndroidPlatform {
    lateinit var applicationContext: Context
}

actual fun platformName(): String = "Android ${android.os.Build.VERSION.SDK_INT}"

actual fun databasePath(): String =
    File(AndroidPlatform.applicationContext.filesDir, "film_logger.db").absolutePath
