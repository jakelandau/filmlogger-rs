package ca.jakelandau.filmlogger.ui

/**
 * The host's update flow.
 *
 * Android keeps the existing GitHub release check and APK installer. Desktop
 * installers arrive in Phase 3; until then the desktop implementation reports
 * that updates are unavailable.
 */
interface UpdateInstaller {
    /** Check for a newer release and start installing it when found. */
    suspend fun checkAndInstall(): String
}

/** The update flow for this platform. */
expect fun updateInstaller(): UpdateInstaller
