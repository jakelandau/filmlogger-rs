package ca.jakelandau.filmlogger.ui

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import uniffi.filmlogger_rs_ffi.CountEntry
import uniffi.filmlogger_rs_ffi.FilmId
import uniffi.filmlogger_rs_ffi.RatingCounts
import uniffi.filmlogger_rs_ffi.Stats
import uniffi.filmlogger_rs_ffi.Venue
import uniffi.filmlogger_rs_ffi.VenueCounts
import uniffi.filmlogger_rs_ffi.WatchLog
import uniffi.filmlogger_rs_ffi.YearCount

class StatsLogicTest {
    private fun log(watchedAt: String) = WatchLog(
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
        timezone = null,
        notes = null,
        rating = null,
        rewatch = false,
        watchCount = 1,
        format = null,
        formatSummary = "—",
    )

    private fun stats(
        years: List<YearCount> = emptyList(),
        repeatYears: List<YearCount> = emptyList(),
        months: List<CountEntry> = emptyList(),
        firstViewedAt: String? = null,
    ) = Stats(
        totalViewings = years.sumOf { it.count.toInt() }.toUInt(),
        distinctFilms = 0u,
        viewingsByVenue = VenueCounts(0u, 0u),
        viewingsByYear = years,
        viewingsByMonth = months,
        viewingsByProjectionFamily = emptyList(),
        viewingsByMedium = emptyList(),
        viewingsByHomeGroup = emptyList(),
        viewingsByFlag = emptyList(),
        ratings = RatingCounts(0u, 0u, 0u),
        viewingsByGenre = emptyList(),
        filmsByCertification = emptyList(),
        viewingsByDecade = emptyList(),
        totalRuntimeMinutes = 0u,
        runtimeKnownViewings = 0u,
        viewingsWithGenreData = 0u,
        viewingsWithReleaseYear = 0u,
        rewatches = repeatYears.sumOf { it.count.toInt() }.toUInt(),
        rewatchedFilms = 0u,
        topRewatchedFilms = emptyList(),
        rewatchesByYear = repeatYears,
        firstViewedAt = firstViewedAt,
        lastViewedAt = null,
    )

    @Test
    fun lastTwelveMonthsUsesTrailingUtcHalfOpenBounds() {
        val now = Instant.parse("2026-12-14T12:00:00Z")
        val logs = listOf(
            log("2025-12-14T11:59:59Z"), // just before the window
            log("2025-12-14T12:00:00Z"), // exactly the start
            log("2026-06-01T00:00:00Z"),
            log("2026-12-14T12:00:00Z"), // exactly now, excluded by the half-open end
            log("2027-01-01T00:00:00Z"),
        )
        assertEquals(
            listOf("2025-12-14T12:00:00Z", "2026-06-01T00:00:00Z"),
            logsInPeriod(logs, StatsPeriod.Last12Months, now).map { it.watchedAt },
        )
        assertEquals(
            listOf("2026-06-01T00:00:00Z", "2026-12-14T12:00:00Z"),
            logsInPeriod(logs, StatsPeriod.ThisYear, now).map { it.watchedAt },
        )
        assertEquals(5, logsInPeriod(logs, StatsPeriod.AllTime, now).size)
    }

    @Test
    fun specificYearUsesUtcCalendarBounds() {
        val logs = listOf(
            log("2024-12-31T23:59:59Z"),
            log("2025-01-01T00:00:00Z"),
            log("2025-12-31T23:59:59Z"),
            log("2026-01-01T00:00:00Z"),
        )
        assertEquals(
            listOf("2025-01-01T00:00:00Z", "2025-12-31T23:59:59Z"),
            logsInPeriod(logs, StatsPeriod.Year(2025), Instant.parse("2026-03-01T00:00:00Z"))
                .map { it.watchedAt },
        )
    }

    @Test
    fun selectableYearsExcludeTheCurrentAndFutureYears() {
        val logs = listOf(
            log("2024-06-01T00:00:00Z"),
            log("2025-06-01T00:00:00Z"),
            log("2025-07-01T00:00:00Z"),
            log("2026-01-01T00:00:00Z"),
            log("2027-01-01T00:00:00Z"),
        )
        assertEquals(
            listOf(2025, 2024),
            availableStatYears(logs, Instant.parse("2026-03-01T00:00:00Z")),
        )
    }

    @Test
    fun yearColumnsFillEmptyYearsAndKeepFirstAndRepeatSeparate() {
        val now = Instant.parse("2026-03-01T00:00:00Z")
        val source = stats(
            years = listOf(YearCount(2024, 2u), YearCount(2026, 1u)),
            repeatYears = listOf(YearCount(2026, 1u)),
        )
        val columns = yearColumns(source, StatsPeriod.AllTime, now)
        assertEquals(listOf("2024", "2025", "2026"), columns.map { it.label })
        assertEquals(listOf(2, 0, 1), columns.map { it.total })
        assertEquals(listOf(0, 0, 1), columns.map { it.repeatViewings })
        assertEquals(listOf(2, 0, 0), columns.map { it.firstViewings })

        val past = yearColumns(source, StatsPeriod.Year(2024), now)
        assertEquals(listOf("2024"), past.map { it.label })
    }

    @Test
    fun monthColumnsIncludeAllTwelveMonthsInCalendarOrder() {
        val columns = monthColumns(
            stats(months = listOf(CountEntry("January", 2u), CountEntry("December", 1u))),
        )
        assertEquals(12, columns.size)
        assertEquals("Jan", columns.first().label)
        assertEquals("Dec", columns.last().label)
        assertEquals(2, columns.first().total)
        assertEquals(0, columns[5].total)
        assertEquals(1, columns.last().total)
    }

    @Test
    fun watchTimeAndShareFormatting() {
        assertEquals("—", formatWatchTime(0u))
        assertEquals("45m", formatWatchTime(45u))
        assertEquals("2h", formatWatchTime(120u))
        assertEquals("2h 30m", formatWatchTime(150u))
        assertEquals("1d", formatWatchTime(1440u))
        assertEquals("1d 1h", formatWatchTime(1500u))
        assertEquals(38, percentOf(48, 128))
        assertEquals(0, percentOf(3, 0))
        assertEquals("48 · 38%", shareLabel(48, 128))
    }

    @Test
    fun homeFormatsGroupByCatalogOrderWithCoreTotalsAndOtherFallback() {
        val rows = groupHomeFormats(
            media = listOf(
                "vhs" to 2,
                "bluray" to 5,
                "dvd" to 3,
                "streaming" to 4,
                "reel" to 1,
            ),
            mediumGroups = mapOf(
                "vhs" to "tape",
                "bluray" to "disc",
                "dvd" to "disc",
                "streaming" to "digital_broadcast",
            ),
            groupLabels = listOf(
                "disc" to "Disc",
                "tape" to "Tape",
                "digital_broadcast" to "Digital & broadcast",
            ),
            groupTotals = mapOf("disc" to 8, "tape" to 2, "other" to 1),
            mediumLabels = mapOf(
                "vhs" to "VHS",
                "bluray" to "Blu-ray",
                "dvd" to "DVD",
                "streaming" to "Streaming",
            ),
        )
        assertEquals(
            listOf("disc", "tape", "digital_broadcast", "other"),
            rows.map { it.key },
        )
        assertEquals(listOf("Blu-ray" to 5, "DVD" to 3), rows[0].entries)
        assertEquals(8, rows[0].total)
        assertEquals("Other", rows[3].label)
        assertEquals(listOf("reel" to 1), rows[3].entries)
        assertEquals(4, rows[2].total)
    }

    @Test
    fun cadenceUsesThePeriodDenominator() {
        val now = Instant.parse("2026-03-15T12:00:00Z")
        assertEquals(13, cadenceMonths(StatsPeriod.AllTime, "2025-03-01T00:00:00Z", now))
        assertEquals(3, cadenceMonths(StatsPeriod.ThisYear, null, now))
        assertEquals(12, cadenceMonths(StatsPeriod.Last12Months, null, now))
        assertEquals(12, cadenceMonths(StatsPeriod.Year(2025), null, now))
        assertEquals(3, cadenceMonths(StatsPeriod.Year(2026), null, now))
        assertEquals(2.0, cadencePerMonth(26, StatsPeriod.AllTime, "2025-03-01T00:00:00Z", now))
        assertNull(cadencePerMonth(0, StatsPeriod.AllTime, "2025-03-01T00:00:00Z", now))
        assertNull(cadenceMonths(StatsPeriod.AllTime, null, now))
        assertTrue(cadenceLabel(2.0).startsWith("2.0"))
        assertEquals("Jun 2020", formatMonthYear("2020-06-15T12:00:00Z"))
        assertNull(formatMonthYear("not-a-date"))
        assertEquals(
            "Tracking since Jun 2020",
            statsSpanLabel(StatsPeriod.AllTime, "2020-06-15T12:00:00Z", "2026-01-01T00:00:00Z"),
        )
        assertEquals(
            "Jan 2026 – Mar 2026",
            statsSpanLabel(StatsPeriod.ThisYear, "2026-01-15T12:00:00Z", "2026-03-01T00:00:00Z"),
        )
        assertNull(statsSpanLabel(StatsPeriod.AllTime, null, null))
    }
}
