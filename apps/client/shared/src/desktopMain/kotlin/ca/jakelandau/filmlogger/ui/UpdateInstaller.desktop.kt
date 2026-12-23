package ca.jakelandau.filmlogger.ui

import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.UpdateChannel

actual fun updateInstaller(): UpdateInstaller = DesktopUpdateInstaller

private data class InstallOutcome(val message: String, val replacesClient: Boolean = false)

private object DesktopUpdateInstaller : UpdateInstaller {
    override val management: UpdateManagement = updateManagementFor(
        osName = System.getProperty("os.name").orEmpty(),
        isFlatpak = File("/.flatpak-info").isFile,
    )

    override suspend fun checkForUpdate(channel: UpdateChannel): UpdateAvailability =
        withContext(Dispatchers.IO) {
            if (management == UpdateManagement.FLATPAK) {
                return@withContext UpdateAvailability.Unavailable(FLATPAK_UPDATE_GUIDANCE)
            }
            val kind = updateKind()
                ?: return@withContext UpdateAvailability.Unavailable(
                    "Updates are not available for this platform.",
                )
            GitHubUpdater.findUpdate(
                channel = channel,
                kind = kind,
                archToken = archToken(),
            )
        }

    override suspend fun installUpdate(update: AvailableUpdate): String =
        withContext(Dispatchers.IO) {
            check(management != UpdateManagement.FLATPAK) { FLATPAK_UPDATE_GUIDANCE }
            val artifact = GitHubUpdater.download(update)
            val outcome = install(update.kind, artifact)
            if (outcome.replacesClient) {
                // The elevated helper waits for this process to exit before it
                // runs the new installer.
                exitProcess(0)
            }
            outcome.message
        }

    private fun install(kind: UpdateArtifactKind, artifact: File): InstallOutcome = when (kind) {
        UpdateArtifactKind.WINDOWS_INSTALLER -> installWindowsInstaller(artifact)

        UpdateArtifactKind.ANDROID_APK ->
            error("Android artifacts cannot be installed on desktop")
    }
}

/**
 * Decide whether the desktop app updates itself or defers to Flatpak.
 *
 * Only Linux can be a Flatpak client. The sandbox marker is a file rather than
 * an environment variable so flatpak-spawn or a manually exported FLATPAK_ID
 * cannot make a host installation disable its updater.
 */
internal fun updateManagementFor(osName: String, isFlatpak: Boolean): UpdateManagement = when {
    osName.startsWith("Linux", ignoreCase = true) && isFlatpak -> UpdateManagement.FLATPAK
    else -> UpdateManagement.BUILT_IN
}

/**
 * Installs the downloaded Inno Setup installer through an elevated helper.
 *
 * Inno Setup preserves its AppId across upgrades, so running the new installer
 * silently replaces the installed files without an uninstall-first step.
 */
private fun installWindowsInstaller(artifact: File): InstallOutcome {
    val helper = File(artifact.parentFile, "filmlogger-update.cmd")
    helper.writeText(windowsUpdateScript(artifact))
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
 * unlocked), runs the Inno Setup installer silently, then finds the newly
 * installed executable through the uninstall registry and relaunches it through
 * Explorer, so the new app runs at the signed-in user's normal integrity level
 * rather than elevated with this helper. Inno Setup writes its own log to
 * `update.log` beside the installer via `/LOG`.
 */
internal fun windowsUpdateScript(artifact: File): String {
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
        add(
            "\"${artifact.absolutePath}\" /VERYSILENT /SUPPRESSMSGBOXES /NORESTART " +
                "/CLOSEAPPLICATIONS /LOG=\"$log\"",
        )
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
            "    if /i \"%%A\"==\"InstallLocation\" for %%F in (\"%%C\\FilmLogger.exe\") " +
                "do if exist \"%%~fF\" set \"app=%%~fF\"",
        )
        add("  )")
        add(")")
        add("if defined app start \"\" explorer.exe \"%app%\"")
        add(":done")
    }
    return lines.joinToString("\r\n", postfix = "\r\n")
}

/**
 * Runs [script] elevated through ShellExecute's `runas` verb.
 *
 * One elevation prompt covers the whole install sequence. Returns false when
 * the prompt is declined, so the client can report a message instead of
 * exiting with nothing started.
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

private fun updateKind(): UpdateArtifactKind? =
    if (isWindows()) UpdateArtifactKind.WINDOWS_INSTALLER else null
