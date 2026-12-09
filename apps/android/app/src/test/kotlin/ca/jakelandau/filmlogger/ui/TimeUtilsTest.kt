package ca.jakelandau.filmlogger.ui

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
