package ca.jakelandau.filmlogger.ui

import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.UpdateChannel

actual fun updateInstaller(): UpdateInstaller = DesktopUpdateInstaller

private object DesktopUpdateInstaller : UpdateInstaller {
    override suspend fun checkAndInstall(channel: UpdateChannel): String =
        withContext(Dispatchers.IO) {
            val kind = updateKind()
                ?: return@withContext "Updates are not available for this platform."
            if (isWindows() && archToken() != "x64") {
                return@withContext "Windows ARM64 updates are not available."
            }
            val check = GitHubUpdater.check(
                channel = channel,
                kind = kind,
                archToken = archToken(),
            )
            val artifact = check.artifact ?: return@withContext check.message
            val message = install(kind, artifact)
            if (kind == UpdateArtifactKind.WINDOWS_MSI) {
                // The MSI replaces this installation; release the files now.
                exitProcess(0)
            }
            message
        }

    private fun install(kind: UpdateArtifactKind, artifact: File): String = when (kind) {
        UpdateArtifactKind.WINDOWS_MSI -> {
            ProcessBuilder(
                "msiexec",
                "/i",
                artifact.absolutePath,
                "/passive",
                "/norestart",
            ).start()
            "Opening the installer. FilmLogger will close so it can be replaced."
        }

        UpdateArtifactKind.LINUX_DEB, UpdateArtifactKind.LINUX_RPM -> {
            ProcessBuilder("xdg-open", artifact.absolutePath).start()
            "Opening the package installer. If nothing happens, install " +
                "${artifact.name} with your package manager."
        }

        UpdateArtifactKind.ANDROID_APK ->
            error("Android artifacts cannot be installed on desktop")
    }
}

private fun isWindows(): Boolean = System.getProperty("os.name").startsWith("Windows")

private fun archToken(): String {
    val arch = System.getProperty("os.arch").lowercase()
    return if (arch.contains("aarch64") || arch.contains("arm64")) "arm64" else "x64"
}

private fun updateKind(): UpdateArtifactKind? {
    val os = System.getProperty("os.name").lowercase()
    return when {
        os.startsWith("windows") -> UpdateArtifactKind.WINDOWS_MSI
        os.startsWith("linux") -> linuxPackageKind()
        else -> null
    }
}

/** Pick the native package family from `/etc/os-release`, defaulting to DEB. */
private fun linuxPackageKind(): UpdateArtifactKind {
    val fields = runCatching {
        File("/etc/os-release").readLines()
            .mapNotNull { line ->
                val separator = line.indexOf('=')
                if (separator <= 0) {
                    null
                } else {
                    line.substring(0, separator) to
                        line.substring(separator + 1).trim('"')
                }
            }
            .toMap()
    }.getOrDefault(emptyMap())
    val family = (fields["ID"].orEmpty() + " " + fields["ID_LIKE"].orEmpty()).lowercase()
    return when {
        listOf("fedora", "rhel", "centos", "rocky", "alma", "suse", "amzn")
            .any { family.contains(it) } -> UpdateArtifactKind.LINUX_RPM
        else -> UpdateArtifactKind.LINUX_DEB
    }
}
