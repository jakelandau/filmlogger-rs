package ca.jakelandau.filmlogger.ui

import kotlin.test.assertEquals
import kotlin.test.Test
import uniffi.filmlogger_rs_ffi.FilmId
import uniffi.filmlogger_rs_ffi.Venue
import uniffi.filmlogger_rs_ffi.WatchLog

/** Mirrors the desktop `stats-time.test.ts` fixtures exactly. */
class StatsTimeTest {
    private fun log(
        watchedAt: String,
        timezone: String? = "America/New_York",
    ) = WatchLog(
        id = 1,
        filmId = FilmId.Imdb("tt0000001"),
        imdbId = null,
        tmdbId = null,
        title = "Film",
        releaseYear = null,
        posterPath = null,
        certifications = null,
        venue = Venue.THEATRE,
        watchedAt = watchedAt,
        timezone = timezone,
        notes = null,
        rating = null,
        rewatch = false,
        watchCount = 1,
        format = null,
        formatSummary = "—",
    )

    // America/New_York, after the 2026-11-01 switch to EST (UTC-5).
    private val fixtures = listOf(
        log("2026-11-16T02:30:00Z"), // Sunday 21:30
        log("2026-11-16T02:45:00Z"), // Sunday 21:45
        log("2026-11-16T14:05:00Z"), // Monday 09:05
        log("2026-11-17T02:30:00Z"), // Monday 21:30
    )

    @Test
    fun weekdaysBucketInTheLogsZoneMondayFirstWithEmptyDaysIncluded() {
        assertEquals(
            listOf(
                "Monday" to 2,
                "Tuesday" to 0,
                "Wednesday" to 0,
                "Thursday" to 0,
                "Friday" to 0,
                "Saturday" to 0,
                "Sunday" to 2,
            ),
            weekdayCounts(fixtures),
        )
    }

    @Test
    fun timeOfDayBucketsInTheLogsZoneMidnightFirstWithEmptyQuadrantsIncluded() {
        assertEquals(
            listOf(
                "00:00–06:00" to 0,
                "06:00–12:00" to 1,
                "12:00–18:00" to 0,
                "18:00–24:00" to 3,
            ),
            timeOfDayCounts(fixtures),
        )
    }

    @Test
    fun unknownZoneFallsBackToTheDeviceZone() {
        assertEquals(1, weekdayCounts(listOf(log("2026-11-16T02:30:00Z", "Not/AZone"))).sumOf { it.second })
        assertEquals(1, timeOfDayCounts(listOf(log("2026-11-16T02:30:00Z", null))).sumOf { it.second })
    }

    @Test
    fun unparseableTimestampsAreSkipped() {
        assertEquals(0, weekdayCounts(listOf(log("not-a-date"))).sumOf { it.second })
        assertEquals(7, weekdayCounts(listOf(log("not-a-date"))).size)
        assertEquals(0, timeOfDayCounts(listOf(log("not-a-date"))).sumOf { it.second })
        assertEquals(4, timeOfDayCounts(listOf(log("not-a-date"))).size)
    }
}
