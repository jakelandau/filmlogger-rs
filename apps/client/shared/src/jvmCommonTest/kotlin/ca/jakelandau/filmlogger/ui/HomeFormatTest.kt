package ca.jakelandau.filmlogger.ui

import kotlin.test.assertEquals
import kotlin.test.Test
import uniffi.filmlogger_rs_ffi.Format
import uniffi.filmlogger_rs_ffi.FormatOption
import uniffi.filmlogger_rs_ffi.HomeMedium
import uniffi.filmlogger_rs_ffi.HomeMediumOption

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
