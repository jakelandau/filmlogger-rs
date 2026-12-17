package ca.jakelandau.filmlogger.ui

import ca.jakelandau.filmlogger.platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.UpdateChannel

actual fun updateInstaller(): UpdateInstaller = AndroidUpdateInstaller

private object AndroidUpdateInstaller : UpdateInstaller {
    override suspend fun checkForUpdate(channel: UpdateChannel): UpdateAvailability =
        withContext(Dispatchers.IO) {
            GitHubUpdater.findUpdate(
                channel = channel,
                kind = UpdateArtifactKind.ANDROID_APK,
                archToken = "arm64",
            )
        }

    override suspend fun installUpdate(update: AvailableUpdate): String {
        // Play Protect treats a sideloaded app that declares
        // REQUEST_INSTALL_PACKAGES and hands APKs to the package installer as a
        // potential dropper. Hand the download to the browser instead; Android
        // verifies the APK signing certificate on install.
        withContext(Dispatchers.Main) {
            platform().openUrl(update.downloadUrl)
        }
        return "Opening v${update.version} in your browser. " +
            "Download and install the update there."
    }
}
