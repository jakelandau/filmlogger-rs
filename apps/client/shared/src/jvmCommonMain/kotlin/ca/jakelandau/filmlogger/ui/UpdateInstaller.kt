package ca.jakelandau.filmlogger.ui

import uniffi.filmlogger_rs_ffi.UpdateChannel

/**
 * A newer release that can be downloaded and installed.
 *
 * The release's checksum manifest and signature URLs travel with the update so
 * desktop downloading can verify them without another API round trip.
 */
data class AvailableUpdate(
    val version: String,
    val assetName: String,
    val downloadUrl: String,
    val sumsUrl: String,
    val signatureUrl: String,
    val kind: UpdateArtifactKind,
)

/** How this installation receives updates. */
enum class UpdateManagement {
    /** The app checks GitHub Releases and installs the matching artifact. */
    BUILT_IN,

    /** Flatpak owns installation and updates for the sandboxed app. */
    FLATPAK,
}

/** User-facing explanation for a Flatpak installation, where the app cannot self-update. */
const val FLATPAK_UPDATE_GUIDANCE: String =
    "Updates are managed by Flatpak. Use your software center or run " +
        "\"flatpak update ca.jakelandau.filmlogger\". Stable and beta builds are " +
        "selected when you install the Flatpak."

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
    /** How this installation receives updates; defaults to the built-in updater. */
    val management: UpdateManagement
        get() = UpdateManagement.BUILT_IN

    /**
     * Check [channel] for a newer release without downloading it.
     *
     * Blocking network I/O: call from `Dispatchers.IO`.
     */
    suspend fun checkForUpdate(channel: UpdateChannel): UpdateAvailability

    /**
     * Start the platform's update handoff for [update], returning a status message.
     *
     * Windows downloads, verifies, and launches the elevated installer and exits
     * the process; Android opens the download in the browser for the user to
     * install there. Flatpak installs are updated externally and never reach
     * this method.
     */
    suspend fun installUpdate(update: AvailableUpdate): String
}

/** The update flow for this platform. */
expect fun updateInstaller(): UpdateInstaller
