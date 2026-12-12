package ca.jakelandau.filmlogger.ui

import uniffi.filmlogger_rs_ffi.UpdateChannel

/**
 * The host's update flow for the selected release channel.
 *
 * Android installs the verified APK; desktop opens the verified MSI or
 * DEB/RPM with the platform installer.
 */
interface UpdateInstaller {
    /** Check [channel] for a newer release and start installing it when found. */
    suspend fun checkAndInstall(channel: UpdateChannel): String
}

/** The update flow for this platform. */
expect fun updateInstaller(): UpdateInstaller
