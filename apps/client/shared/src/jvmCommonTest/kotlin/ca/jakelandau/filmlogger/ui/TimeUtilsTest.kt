package ca.jakelandau.filmlogger.ui

import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.Test

class TimeUtilsTest {
    @Test
    fun displayUsesFullMonth24HourTimeAndZone() {
        assertEquals(
            "June 1, 2020, 08:00 EDT",
            TimeUtils.display("2020-06-01T12:00:00Z", ZoneId.of("America/New_York")),
        )
    }

    @Test
    fun logDateAppendsTheZoneOnlyWhenItDiffers() {
        assertEquals(
            "Mon, 1 Jun 2020 · 08:00 (America/New_York)",
            TimeUtils.logDate(
                "2020-06-01T12:00:00Z",
                zone = ZoneId.of("America/New_York"),
                deviceZone = ZoneId.of("UTC"),
            ),
        )
        assertEquals(
            "Mon, 1 Jun 2020 · 08:00",
            TimeUtils.logDate(
                "2020-06-01T12:00:00Z",
                zone = ZoneId.of("America/New_York"),
                deviceZone = ZoneId.of("America/New_York"),
            ),
        )
    }

    @Test
    fun logDateReturnsAnUnparseableInstantUnchanged() {
        assertEquals(
            "not-a-date",
            TimeUtils.logDate("not-a-date", ZoneId.of("America/New_York"), ZoneId.of("UTC")),
        )
    }

    @Test
    fun dstGapIsRejectedWithAnActionableReason() {
        val zone = ZoneId.of("America/New_York")
        val problem = TimeUtils.localInputProblem("2024-03-10 02:30", zone)
        assertEquals(
            "That local time does not exist in America/New_York because of a daylight-saving change.",
            problem,
        )
        assertEquals("", TimeUtils.fromLocalInput("2024-03-10 02:30", zone))
    }

    @Test
    fun dstOverlapResolvesToTheEarlierInstant() {
        val zone = ZoneId.of("America/New_York")
        assertEquals(null, TimeUtils.localInputProblem("2024-11-03 01:30", zone))
        assertEquals(
            "2024-11-03T05:30:00Z",
            TimeUtils.fromLocalInput("2024-11-03 01:30", zone),
        )
    }

    @Test
    fun invalidLocalInputExplainsTheExpectedFormat() {
        assertEquals(
            "Use yyyy-MM-dd HH:mm for the watched-at date and time.",
            TimeUtils.localInputProblem("not a date", ZoneId.of("UTC")),
        )
    }
}
