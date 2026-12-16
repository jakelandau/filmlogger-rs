package ca.jakelandau.filmlogger.ui

import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.UpdateChannel

actual fun updateInstaller(): UpdateInstaller = DesktopUpdateInstaller

/** The display name jpackage writes for this application's MSI product. */
private const val FILMLOGGER_DISPLAY_NAME = "FilmLogger"

/** MSI product codes are GUIDs; the legacy Tauri entry is a plain key name. */
private val MSI_PRODUCT_CODE =
    Regex("\\{[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}}")

/** Uninstall registry locations that can hold the per-machine MSI product. */
private val UNINSTALL_ROOTS = listOf(
    "HKLM\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall",
    "HKLM\\SOFTWARE\\WOW6432Node\\Microsoft\\Windows\\CurrentVersion\\Uninstall",
    "HKCU\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall",
)

private data class InstallOutcome(val message: String, val replacesClient: Boolean = false)

private object DesktopUpdateInstaller : UpdateInstaller {
    override suspend fun checkForUpdate(channel: UpdateChannel): UpdateAvailability =
        withContext(Dispatchers.IO) {
            val kind = updateKind()
                ?: return@withContext UpdateAvailability.Unavailable(
                    "Updates are not available for this platform.",
                )
            if (isWindows() && archToken() != "x64") {
                return@withContext UpdateAvailability.Unavailable(
                    "Windows ARM64 updates are not available.",
                )
            }
            GitHubUpdater.findUpdate(
                channel = channel,
                kind = kind,
                archToken = archToken(),
            )
        }

    override suspend fun installUpdate(update: AvailableUpdate): String =
        withContext(Dispatchers.IO) {
            val artifact = GitHubUpdater.download(update)
            val outcome = install(update.kind, artifact)
            if (outcome.replacesClient) {
                // The elevated helper waits for this process to exit before it
                // removes the old product and runs the new MSI.
                exitProcess(0)
            }
            outcome.message
        }

    private fun install(kind: UpdateArtifactKind, artifact: File): InstallOutcome = when (kind) {
        UpdateArtifactKind.WINDOWS_MSI -> installWindowsMsi(artifact)

        UpdateArtifactKind.LINUX_DEB, UpdateArtifactKind.LINUX_RPM -> {
            ProcessBuilder("xdg-open", artifact.absolutePath).start()
            InstallOutcome(
                "Opening the package installer. If nothing happens, install " +
                    "${artifact.name} with your package manager.",
            )
        }

        UpdateArtifactKind.ANDROID_APK ->
            error("Android artifacts cannot be installed on desktop")
    }
}

/**
 * Installs the downloaded MSI through an elevated helper.
 *
 * Windows Installer identifies a product by its ProductCode, and jpackage
 * derives that code from the app version. Prereleases share the stable version,
 * so a newer prerelease MSI is the *same* product as the installed one and
 * `msiexec /i` only re-runs the installed package without changing anything.
 * Removing the installed product first turns every release into a clean
 * install, including a later stable release over a prerelease.
 */
private fun installWindowsMsi(artifact: File): InstallOutcome {
    val helper = File(artifact.parentFile, "filmlogger-update.cmd")
    helper.writeText(windowsUpdateScript(artifact, installedProductCodes()))
    if (!startElevated(helper)) {
        return InstallOutcome(
            "The Windows installer was not started. Approve the elevation prompt " +
                "and try again.",
        )
    }
    return InstallOutcome(
        "Opening the installer. FilmLogger will close so it can be replaced.",
        replacesClient = true,
    )
}

/**
 * Builds the elevated helper script that replaces the installed application.
 *
 * The script waits for the client to exit (so the install directory is
 * unlocked), removes the [productCodes] MSI products, then runs [artifact].
 * After a successful install it finds the installed executable through the
 * uninstall registry and relaunches it through Explorer, so the new app runs
 * at the signed-in user's normal integrity level rather than elevated with
 * this helper. Both `msiexec` runs append to `update.log` beside the MSI.
 */
internal fun windowsUpdateScript(artifact: File, productCodes: List<String>): String {
    val log = File(artifact.parentFile, "update.log").absolutePath
    val lines = buildList {
        add("@echo off")
        add("rem Wait for FilmLogger to exit so its files are unlocked.")
        add("set /a tries=0")
        add(":wait")
        add("tasklist /FI \"IMAGENAME eq FilmLogger.exe\" 2>nul | find /I \"FilmLogger.exe\" >nul")
        add("if errorlevel 1 goto install")
        add("set /a tries+=1")
        add("if %tries% geq 30 goto install")
        add("timeout /t 1 /nobreak >nul")
        add("goto wait")
        add(":install")
        productCodes.forEach { code ->
            add("msiexec /x $code /passive /norestart /l*v+ \"$log\"")
        }
        add("msiexec /i \"${artifact.absolutePath}\" /passive /norestart /l*v+ \"$log\"")
        add("if errorlevel 1 goto done")
        add("rem Find the newly installed app; the user may have chosen a custom directory.")
        add("set \"app=\"")
        add(
            "for %%R in (\"HKLM\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall\" " +
                "\"HKLM\\SOFTWARE\\WOW6432Node\\Microsoft\\Windows\\CurrentVersion\\Uninstall\" " +
                "\"HKCU\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall\") do (",
        )
        add(
            "  for /f \"tokens=1,2,*\" %%A in ('reg query \"%%~R\" /s /f \"FilmLogger\" /d " +
                "2^>nul ^| findstr /i \"InstallLocation\"') do (",
        )
        add(
            "    if /i \"%%A\"==\"InstallLocation\" if exist \"%%C\\FilmLogger.exe\" " +
                "set \"app=%%C\\FilmLogger.exe\"",
        )
        add("  )")
        add(")")
        add("if defined app start \"\" explorer.exe \"%app%\"")
        add(":done")
    }
    return lines.joinToString("\r\n", postfix = "\r\n")
}

/**
 * Extracts installed FilmLogger MSI product codes from `reg query` output.
 *
 * Only GUID keys count: the legacy Tauri uninstall entry uses a plain
 * `FilmLogger` key and must not be touched.
 */
internal fun filmLoggerProductCodes(regQueryOutput: String): List<String> {
    val codes = mutableListOf<String>()
    var key: String? = null
    var isFilmLogger = false

    fun flush() {
        val current = key ?: return
        if (isFilmLogger && MSI_PRODUCT_CODE.matches(current)) codes += current
    }

    for (raw in regQueryOutput.lineSequence()) {
        val line = raw.trimEnd()
        if (line.startsWith("HKEY_")) {
            flush()
            key = line.substringAfterLast('\\')
            isFilmLogger = false
        } else if (key != null && line.trimStart().startsWith("DisplayName")) {
            val displayName = line.substringAfter("REG_SZ", "").trim()
            if (displayName == FILMLOGGER_DISPLAY_NAME) isFilmLogger = true
        }
    }
    flush()
    return codes.distinct()
}

/** MSI product codes for every installed FilmLogger copy, newest first is not needed. */
private fun installedProductCodes(): List<String> =
    UNINSTALL_ROOTS.flatMap { root ->
        runCatching {
            ProcessBuilder("reg", "query", root, "/s", "/f", FILMLOGGER_DISPLAY_NAME, "/d")
                .redirectErrorStream(true)
                .start()
                .inputStream.bufferedReader()
                .use { reader -> reader.readText() }
        }.getOrDefault("")
            .let(::filmLoggerProductCodes)
    }.distinct()

/**
 * Runs [script] elevated through ShellExecute's `runas` verb.
 *
 * One elevation prompt covers the whole uninstall/install sequence. Returns
 * false when the prompt is declined, so the client can report a message
 * instead of exiting with nothing started.
 */
private fun startElevated(script: File): Boolean {
    val path = script.absolutePath.replace("'", "''")
    val process = ProcessBuilder(
        "powershell",
        "-NoProfile",
        "-NonInteractive",
        "-Command",
        "Start-Process -FilePath '$path' -Verb RunAs -WindowStyle Hidden",
    ).start()
    return process.waitFor() == 0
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
