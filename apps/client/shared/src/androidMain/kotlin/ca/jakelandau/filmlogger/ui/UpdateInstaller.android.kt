package ca.jakelandau.filmlogger.ui

import ca.jakelandau.filmlogger.AndroidPlatform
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

    override suspend fun installUpdate(update: AvailableUpdate): String =
        withContext(Dispatchers.IO) {
            val apk = GitHubUpdater.download(update)
            Updater.install(AndroidPlatform.applicationContext, apk)
            "Downloaded v${update.version}. Opening the Android installer…"
        }
}
