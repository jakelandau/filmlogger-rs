package ca.jakelandau.filmlogger

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.InputStream

/** Set once by `MainActivity`; platform code reads the app data directory here. */
object AndroidPlatform {
    lateinit var applicationContext: Context
}

actual fun platform(): Platform = AndroidPlatformImpl

private object AndroidPlatformImpl : Platform {
    override val name: String
        get() = "Android ${Build.VERSION.SDK_INT}"

    override val databasePath: String
        get() = File(AndroidPlatform.applicationContext.filesDir, "film_logger.db").absolutePath

    override val cacheDirectory: File
        get() = AndroidPlatform.applicationContext.cacheDir

    override fun openAsset(path: String): InputStream =
        AndroidPlatform.applicationContext.assets.open(path)

    override fun openUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        AndroidPlatform.applicationContext.startActivity(intent)
    }
}
