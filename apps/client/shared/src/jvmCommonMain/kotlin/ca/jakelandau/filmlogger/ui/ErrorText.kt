package ca.jakelandau.filmlogger.ui

import uniffi.filmlogger_rs_ffi.LoggerException

/**
 * The message to show when an action fails.
 *
 * TMDB and transport failures collapse to a generic, actionable hint: the raw
 * detail can contain request URLs, and it is never useful to the person using
 * the app. Local validation errors keep a specific message.
 */
fun Throwable.userMessage(fallback: String): String = when (this) {
    is LoggerException.Http ->
        "Couldn't reach TMDB. Check your connection and try again."
    is LoggerException.Api -> when (status) {
        401, 403 -> "TMDB rejected the request. Check the API key in this build."
        404 -> "That film wasn't found on TMDB."
        else -> "TMDB returned an error (HTTP $status). Try again later."
    }
    is LoggerException.FilmNotFound -> "That film wasn't found on TMDB."
    is LoggerException.NoCompiledApiKey ->
        "This build has no TMDB API key, so online features are unavailable."
    is LoggerException.MissingFormat -> "Choose a viewing format."
    is LoggerException.VenueFormatMismatch -> "That format doesn't match the venue."
    is LoggerException.ProjectionScreenMismatch ->
        "That projection doesn't match the screen type."
    is LoggerException.FlagMismatch -> "That presentation flag doesn't match the format."
    is LoggerException.InvalidWatchCount -> "Watch count must be at least 1."
    is LoggerException.NoTmdbId -> "This film has no TMDB id to refresh."
    is LoggerException.LogNotFound -> "That viewing no longer exists."
    is LoggerException.SchemaTooNew ->
        "This database was created by a newer version of FilmLogger."
    is LoggerException.InvalidFilmId -> "That film id isn't valid."
    is LoggerException.InvalidStoredLog -> "That stored viewing is corrupt."
    is LoggerException.InvalidImport -> "Import failed: $detail"
    is LoggerException.InvalidExport -> "Export failed: $detail"
    is LoggerException.InvalidStatsScope -> "That statistics period isn't available."
    is LoggerException.Migration -> detail
    is LoggerException.Io, is LoggerException.Database, is LoggerException.Serde -> fallback
    else -> message?.takeIf { it.isNotBlank() } ?: fallback
}
