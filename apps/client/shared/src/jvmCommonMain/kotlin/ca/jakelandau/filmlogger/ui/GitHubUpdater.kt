package ca.jakelandau.filmlogger.ui

import ca.jakelandau.filmlogger.APP_VERSION
import ca.jakelandau.filmlogger.platform
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import uniffi.filmlogger_rs_ffi.UpdateChannel

/** The release artifact this host can install. */
enum class UpdateArtifactKind(
    val suffixes: List<String>,
    val archTokens: List<String>,
) {
    WINDOWS_INSTALLER(listOf(".exe"), listOf("x64", "arm64")),
    LINUX_DEB(listOf(".deb"), listOf("x64", "arm64")),
    LINUX_RPM(listOf(".rpm"), listOf("x64", "arm64")),
    ANDROID_APK(listOf(".apk"), emptyList()),
}

/**
 * The shared GitHub release client.
 *
 * The release publishes a `SHA256SUMS` manifest and a detached Ed25519
 * signature over that manifest. Checking for an update only reads the release
 * metadata; nothing is downloaded until [download] is called, and only a
 * verified, checksum-matching artifact is returned.
 */
object GitHubUpdater {
    private const val REPO = "jakelandau/filmlogger-rs"
    private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val RELEASES_URL = "https://api.github.com/repos/$REPO/releases?per_page=100"
    private const val SUMS = "SHA256SUMS"
    private const val SUMS_SIG = "SHA256SUMS.sig"
    private val WHITESPACE = Regex("\\s+")

    // Raw 32-byte Ed25519 public key. The private key lives outside the repo
    // (`~/.filmlogger/update-signing-key.pem`) and in the UPDATE_SIGNING_KEY
    // Actions secret; only this public half is embedded.
    private const val PUBLIC_KEY_BASE64 = "QU+bAxCC36qyDVgpSle9JNwBzdKW/xWqv1UjGR76yOk="

    private data class Release(
        val tag: String,
        val assets: Map<String, String>,
        val draft: Boolean = false,
    )

    /**
     * Check [channel] for a newer release and describe it without downloading.
     *
     * Blocking network I/O: call from `Dispatchers.IO`.
     */
    fun findUpdate(
        currentVersion: String = APP_VERSION,
        channel: UpdateChannel,
        kind: UpdateArtifactKind,
        archToken: String,
    ): UpdateAvailability {
        val release = fetchRelease(channel)
        val version = release.tag.removePrefix("v")
        if (!UpdateLogic.isNewer(version, currentVersion)) {
            return UpdateAvailability.UpToDate(currentVersion)
        }

        // Only consider assets named for this tag, so an unrelated extra upload
        // cannot win selection just by sorting first.
        val candidates = release.assets.keys.filter {
            it.startsWith("filmlogger-${release.tag}-")
        }
        val assetName = selectAsset(candidates, kind, archToken)
            ?: return UpdateAvailability.Unavailable(
                "The latest release has no ${kind.suffixes.joinToString("/")} " +
                    "artifact for $archToken.",
            )

        return UpdateAvailability.Available(
            AvailableUpdate(
                version = version,
                assetName = assetName,
                downloadUrl = release.assets[assetName] ?: error("missing asset URL"),
                sumsUrl = release.assets[SUMS] ?: error("release is missing $SUMS"),
                signatureUrl = release.assets[SUMS_SIG]
                    ?: error("release is missing $SUMS_SIG"),
                kind = kind,
            ),
        )
    }

    /**
     * Download and verify the artifact for [update].
     *
     * Verifies the Ed25519 signature over `SHA256SUMS`, then the artifact's
     * SHA-256. Blocking network/disk I/O: call from `Dispatchers.IO`.
     */
    fun download(update: AvailableUpdate): File {
        val sums = fetchBytes(update.sumsUrl)
        val signature = fetchBytes(update.signatureUrl)
        verifySignature(sums, signature)

        val expected = parseChecksums(sums)[update.assetName]
            ?: error("${update.assetName} is not listed in $SUMS")
        val safeName = safeAssetName(update.assetName)
            ?: error("invalid update asset name")
        val target = File(platform().cacheDirectory, "updates/$safeName")
        target.parentFile?.mkdirs()
        val temporary = File(target.parentFile, "$safeName.part")
        try {
            fetchToFile(update.downloadUrl, temporary)
            val actual = sha256(temporary)
            if (!actual.equals(expected, ignoreCase = true)) {
                error("checksum mismatch for ${update.assetName}")
            }
            moveIntoPlace(temporary, target)
            return target
        } catch (t: Throwable) {
            temporary.delete()
            throw t
        }
    }

    /** A bare filename safe to place under the updates cache directory. */
    internal fun safeAssetName(name: String): String? {
        if (name.isEmpty() || name == "." || name == "..") return null
        if (name.contains('/') || name.contains('\\')) return null
        if (!name.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }) {
            return null
        }
        return name
    }

    private fun moveIntoPlace(source: File, target: File) {
        val sourcePath = source.toPath()
        val targetPath = target.toPath()
        try {
            Files.move(
                sourcePath,
                targetPath,
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun fetchRelease(channel: UpdateChannel): Release = when (channel) {
        UpdateChannel.STABLE -> parseRelease(
            JsonParser.parseString(
                fetchBytes(LATEST_URL, acceptJson = true).toString(Charsets.UTF_8),
            ).asJsonObject,
        ) ?: error("release has no tag_name")

        UpdateChannel.PRERELEASE -> {
            val body = fetchBytes(RELEASES_URL, acceptJson = true).toString(Charsets.UTF_8)
            JsonParser.parseString(body).asJsonArray
                .mapNotNull { element -> parseRelease(element.asJsonObject) }
                .filterNot { release -> release.draft }
                .maxWithOrNull(Comparator { a, b -> UpdateLogic.compare(a.tag, b.tag) })
                ?: error("no releases found")
        }
    }

    private fun parseRelease(root: JsonObject): Release? {
        val tag = root.get("tag_name")?.asString ?: return null
        val assets = root.getAsJsonArray("assets")?.mapNotNull { element ->
            val asset = element.asJsonObject
            val name = asset.get("name")?.asString ?: return@mapNotNull null
            val url = asset.get("browser_download_url")?.asString ?: return@mapNotNull null
            name to url
        }?.toMap().orEmpty()
        val draft = root.get("draft")?.asBoolean ?: false
        return Release(tag, assets, draft)
    }

    /** Pick the artifact whose name carries the requested suffix and arch. */
    internal fun selectAsset(
        names: Collection<String>,
        kind: UpdateArtifactKind,
        archToken: String,
    ): String? {
        if (kind.archTokens.isNotEmpty() && archToken !in kind.archTokens) {
            return null
        }
        val suffixes = kind.suffixes
        return names
            .filter { name ->
                suffixes.any { name.endsWith(it, ignoreCase = true) } &&
                    (kind.archTokens.isEmpty() ||
                        name.contains(archToken, ignoreCase = true))
            }
            .sorted()
            .firstOrNull()
    }

    internal fun parseChecksums(bytes: ByteArray): Map<String, String> =
        bytes.toString(Charsets.UTF_8)
            .lineSequence()
            .mapNotNull { line ->
                val parts = line.trim().split(WHITESPACE, limit = 2)
                if (parts.size != 2) return@mapNotNull null
                val name = parts[1].removePrefix("*")
                parts[0].lowercase() to name
            }
            .associate { (hash, name) -> name to hash }

    internal fun verifySignature(
        message: ByteArray,
        signature: ByteArray,
        publicKeyBase64: String = PUBLIC_KEY_BASE64,
    ) {
        verifyEd25519(message, signature, publicKeyBase64)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fetchBytes(url: String, acceptJson: Boolean = false): ByteArray {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "FilmLogger-${APP_VERSION}")
        if (acceptJson) {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            if (connection.responseCode !in 200..299) {
                error("GitHub returned HTTP ${connection.responseCode}")
            }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun fetchToFile(url: String, destination: File) {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 120_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "FilmLogger-${APP_VERSION}")
        try {
            if (connection.responseCode !in 200..299) {
                error("Download failed with HTTP ${connection.responseCode}")
            }
            connection.inputStream.use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        } finally {
            connection.disconnect()
        }
    }
}
