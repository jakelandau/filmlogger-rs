package ca.jakelandau.filmlogger.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import uniffi.filmlogger_rs_ffi.LoggerException
import uniffi.filmlogger_rs_ffi.Venue

class ErrorTextTest {
    @Test
    fun httpErrorsNeverShowTheRequestDetail() {
        val error = LoggerException.Http(
            "error sending request for url " +
                "(https://api.themoviedb.org/3/search/movie?api_key=SECRET)",
        )
        val text = error.userMessage("search failed")
        assertEquals(
            "Couldn't reach TMDB. Check your connection and try again.",
            text,
        )
        assertFalse(text.contains("SECRET"))
        assertFalse(text.contains("api_key"))
    }

    @Test
    fun apiErrorsShowOnlyTheStatus() {
        val text = LoggerException.Api(500, "api_key=SECRET").userMessage("search failed")
        assertEquals("TMDB returned an error (HTTP 500). Try again later.", text)
        assertFalse(text.contains("SECRET"))
    }

    @Test
    fun validationErrorsStayActionable() {
        assertEquals(
            "Choose a viewing format.",
            LoggerException.MissingFormat(Venue.THEATRE).userMessage("add failed"),
        )
    }

    @Test
    fun importErrorsKeepTheirReason() {
        assertEquals(
            "Import failed: integrity check failed",
            LoggerException.InvalidImport("integrity check failed").userMessage("import failed"),
        )
    }

    @Test
    fun migrationErrorsShowTheBackupPath() {
        val detail = "database migration failed; a backup was saved at watch_log.db.bak-v2: disk full"
        assertEquals(
            detail,
            LoggerException.Migration(detail).userMessage("Couldn't open FilmLogger."),
        )
    }

    @Test
    fun unrelatedThrowablesKeepTheirMessage() {
        assertEquals(
            "raw detail",
            IllegalStateException("raw detail").userMessage("save failed"),
        )
    }

    @Test
    fun blankMessagesUseTheFallback() {
        assertTrue(
            IllegalStateException("   ").userMessage("save failed").contains("save failed"),
        )
    }
}
