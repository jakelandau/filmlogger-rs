package ca.jakelandau.filmlogger.ui

import ca.jakelandau.filmlogger.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.filmlogger_rs_ffi.UpdateChannel

actual fun updateInstaller(): UpdateInstaller = AndroidUpdateInstaller

private object AndroidUpdateInstaller : UpdateInstaller {
    override suspend fun checkAndInstall(channel: UpdateChannel): String =
        withContext(Dispatchers.IO) {
            val check = GitHubUpdater.check(
                channel = channel,
                kind = UpdateArtifactKind.ANDROID_APK,
                archToken = "arm64",
            )
            val apk = check.artifact ?: return@withContext check.message
            Updater.install(AndroidPlatform.applicationContext, apk)
            "${check.message} Opening the Android installer…"
        }
}
