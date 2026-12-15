package ca.jakelandau.filmlogger.ui

import uniffi.filmlogger_rs_ffi.UpdateChannel

/**
 * A newer release that can be downloaded and installed.
 *
 * The release's checksum manifest and signature URLs travel with the update so
 * downloading can verify them without another API round trip.
 */
data class AvailableUpdate(
    val version: String,
    val assetName: String,
    val downloadUrl: String,
    val sumsUrl: String,
    val signatureUrl: String,
    val kind: UpdateArtifactKind,
)

/** The result of checking for a newer release without downloading it. */
sealed interface UpdateAvailability {
    /** A newer release is available for this host. */
    data class Available(val update: AvailableUpdate) : UpdateAvailability

    /** The current version is already the newest release on the channel. */
    data class UpToDate(val version: String) : UpdateAvailability

    /** This host cannot install updates from the channel. */
    data class Unavailable(val message: String) : UpdateAvailability
}

/**
 * The host's update flow for the selected release channel.
 *
 * Checking and installing are separate so the UI can ask the user before
 * anything is downloaded or a Windows installer is launched.
 */
interface UpdateInstaller {
    /**
     * Check [channel] for a newer release without downloading it.
     *
     * Blocking network I/O: call from `Dispatchers.IO`.
     */
    suspend fun checkForUpdate(channel: UpdateChannel): UpdateAvailability

    /**
     * Download, verify, and install [update], returning a status message.
     *
     * On Windows this launches the elevated installer and exits the process.
     * Blocking network/disk I/O: call from `Dispatchers.IO`.
     */
    suspend fun installUpdate(update: AvailableUpdate): String
}

/** The update flow for this platform. */
expect fun updateInstaller(): UpdateInstaller
