package ca.jakelandau.filmlogger.ui

import ca.jakelandau.filmlogger.APP_VERSION
import ca.jakelandau.filmlogger.platform
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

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
    private val urls = ConcurrentHashMap<String, String>()
    private val pruned = AtomicBoolean(false)

    fun url(path: String): String {
        val key = "$APP_VERSION/$path"
        urls[key]?.let { return it }
        synchronized(lock) {
            urls[key]?.let { return it }
            val root = File(platform().cacheDirectory, "assets")
            val target = File(root, key)
            if (!target.exists()) {
                if (pruned.compareAndSet(false, true)) pruneStaleVersions(root)
                target.parentFile?.mkdirs()
                val temporary = File(
                    target.parentFile,
                    "${target.name}.part-${UUID.randomUUID()}",
                )
                try {
                    platform().openAsset(path).use { input ->
                        temporary.outputStream().use { input.copyTo(it) }
                    }
                    if (!temporary.renameTo(target)) {
                        temporary.copyTo(target, overwrite = true)
                        temporary.delete()
                    }
                } finally {
                    temporary.delete()
                }
            }
            val url = target.fileUrl()
            urls[key] = url
            return url
        }
    }

    /**
     * Drop version directories that have not been touched for a month. Avoid
     * deleting a concurrently running older install's freshly extracted assets.
     */
    private fun pruneStaleVersions(root: File) {
        val cutoff = System.currentTimeMillis() - STALE_AFTER_MILLIS
        root.listFiles()?.forEach { entry ->
            if (entry.isDirectory && entry.name != APP_VERSION &&
                entry.lastModified() < cutoff
            ) {
                entry.deleteRecursively()
            }
        }
    }

    private const val STALE_AFTER_MILLIS = 30L * 24 * 60 * 60 * 1000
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
