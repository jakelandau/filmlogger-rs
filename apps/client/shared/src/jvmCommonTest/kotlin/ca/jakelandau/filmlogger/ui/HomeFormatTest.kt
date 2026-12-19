package ca.jakelandau.filmlogger.ui

import kotlin.test.assertEquals
import kotlin.test.Test
import uniffi.filmlogger_rs_ffi.Dci
import uniffi.filmlogger_rs_ffi.Format
import uniffi.filmlogger_rs_ffi.FormatCatalog
import uniffi.filmlogger_rs_ffi.FormatGroup
import uniffi.filmlogger_rs_ffi.FormatLegality
import uniffi.filmlogger_rs_ffi.FormatOption
import uniffi.filmlogger_rs_ffi.HomeFormatLegality
import uniffi.filmlogger_rs_ffi.HomeMedium
import uniffi.filmlogger_rs_ffi.HomeMediumOption
import uniffi.filmlogger_rs_ffi.Projection
import uniffi.filmlogger_rs_ffi.ScreenClass
import uniffi.filmlogger_rs_ffi.Venue

class HomeFormatTest {
    @Test
    fun threeDBluRayForcesTheThreeDFlag() {
        val format = Format.Home(HomeMedium.BluRay3D, threeD = true, hfr = false)
        assertEquals(listOf(FormatFlag.THREE_D), formatFlags(format))
    }

    @Test
    fun uhdBluRayExposesOptionalHfr() {
        val format = Format.Home(HomeMedium.UhdBluRay, threeD = false, hfr = true)
        assertEquals(listOf(FormatFlag.HFR), formatFlags(format))
    }

    @Test
    fun venueDefaultsAreUsableWithoutTouchingThePicker() {
        val catalog = FormatCatalog(
            families = listOf(FormatOption("dci", "Digital (DCI)")),
            technologies = listOf(
                FormatGroup("dci", listOf(FormatOption("2k_lamp", "2K xenon"))),
            ),
            screens = listOf(
                FormatGroup("dci", listOf(FormatOption("regular", "Regular"))),
            ),
            mediums = listOf(HomeMediumOption("bluray", "Blu-ray", "disc")),
            mediumGroups = listOf(FormatOption("disc", "Disc")),
            flagLabels = emptyList(),
            legal = listOf(
                FormatLegality("dci", "2k_lamp", "regular", emptyList(), emptyList()),
            ),
            homeLegal = listOf(
                HomeFormatLegality("bluray", emptyList(), emptyList()),
            ),
        )
        assertEquals(
            Format.Home(HomeMedium.BluRay, threeD = false, hfr = false),
            defaultFormatFor(catalog, Venue.HOME),
        )
        assertEquals(
            Format.Theatre(
                projection = Projection.Dci(Dci.Lamp2K),
                screen = ScreenClass.Regular,
                threeD = false,
                hfr = false,
                dbox = false,
            ),
            defaultFormatFor(catalog, Venue.THEATRE),
        )
    }

    @Test
    fun groupedMediumOptionsFollowCatalogGroupOrderAndAppendLegacyCustom() {
        val groups = listOf(
            FormatOption("disc", "Disc"),
            FormatOption("tape", "Tape"),
            FormatOption("digital_broadcast", "Digital & broadcast"),
        )
        val mediums = listOf(
            HomeMediumOption("bluray", "Blu-ray", "disc"),
            HomeMediumOption("vhs", "VHS", "tape"),
            HomeMediumOption("streaming", "Streaming", "digital_broadcast"),
        )
        assertEquals(
            listOf(
                "Disc" to listOf("bluray" to "Blu-ray"),
                "Tape" to listOf("vhs" to "VHS"),
                "Digital & broadcast" to listOf("streaming" to "Streaming"),
                "Custom" to listOf("custom" to "Custom…"),
            ),
            groupedMediumOptions(mediums, groups, "bluray", ""),
        )
        assertEquals(
            listOf(
                "Disc" to listOf("bluray" to "Blu-ray"),
                "Tape" to listOf("vhs" to "VHS"),
                "Digital & broadcast" to listOf("streaming" to "Streaming"),
                "Custom" to listOf("custom" to "Reel"),
            ),
            groupedMediumOptions(mediums, groups, "custom", "Reel"),
        )
    }
}
