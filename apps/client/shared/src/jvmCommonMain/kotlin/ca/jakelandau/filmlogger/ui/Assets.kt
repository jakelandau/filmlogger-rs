package ca.jakelandau.filmlogger.ui

import ca.jakelandau.filmlogger.APP_VERSION
import ca.jakelandau.filmlogger.platform
import java.io.File

/**
 * A Coil model for an SVG bundled under `shared/src/jvmCommonMain/resources`.
 *
 * Android cannot hand Coil a classpath resource directly and desktop cannot
 * read `file:///android_asset`, so both platforms get the same extracted file
 * URL. Extraction happens once per process (and once per app version on disk);
 * the version directory keeps a rebuilt asset from being shadowed by the copy
 * an older build extracted.
 */
fun assetUrl(path: String): String = AssetCache.url(path)

private object AssetCache {
    private val lock = Any()

    fun url(path: String): String {
        val root = File(platform().cacheDirectory, "assets")
        val target = File(root, "$APP_VERSION/$path")
        if (!target.exists()) {
            synchronized(lock) {
                if (!target.exists()) {
                    pruneOtherVersions(root)
                    target.parentFile?.mkdirs()
                    platform().openAsset(path).use { input ->
                        target.outputStream().use { input.copyTo(it) }
                    }
                }
            }
        }
        return target.fileUrl()
    }

    /** Drop extractions from other app versions, including the pre-versioned layout. */
    private fun pruneOtherVersions(root: File) {
        root.listFiles()?.forEach { entry ->
            if (entry.name != APP_VERSION) entry.deleteRecursively()
        }
    }
}

/**
 * A `file:///…` URL for [this] file.
 *
 * Coil's file fetcher only matches the canonical three-slash form;
 * `File.toURI().toString()` returns `file:/C:/…` (one slash), which leaves the
 * image with no fetcher and renders nothing. `rawPath` keeps spaces and other
 * special characters percent-encoded.
 */
private fun File.fileUrl(): String = "file://" + toURI().rawPath
