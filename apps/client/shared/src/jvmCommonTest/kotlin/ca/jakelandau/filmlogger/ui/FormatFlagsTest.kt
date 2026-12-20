package ca.jakelandau.filmlogger.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import uniffi.filmlogger_rs_ffi.Dci
import uniffi.filmlogger_rs_ffi.Format
import uniffi.filmlogger_rs_ffi.Projection
import uniffi.filmlogger_rs_ffi.ScreenClass

class FormatFlagsTest {
    private fun theatre(
        screen: ScreenClass,
        threeD: Boolean = false,
        hfr: Boolean = false,
        dbox: Boolean = false,
    ) = Format.Theatre(
        projection = Projection.Dci(Dci.Laser4K),
        screen = screen,
        threeD = threeD,
        hfr = hfr,
        dbox = dbox,
    )

    @Test
    fun twoDMotionScreensShowMotionButNotThreeD() {
        assertEquals(
            listOf(FormatFlag.MOTION),
            formatFlags(theatre(ScreenClass.FourDx)),
        )
        assertEquals(
            listOf(FormatFlag.MOTION),
            formatFlags(theatre(ScreenClass.Ultra4Dx)),
        )
    }

    @Test
    fun threeDMotionScreenShowsBothFlags() {
        assertEquals(
            listOf(FormatFlag.THREE_D, FormatFlag.MOTION),
            formatFlags(theatre(ScreenClass.FourDx, threeD = true)),
        )
        assertEquals(
            listOf(FormatFlag.THREE_D, FormatFlag.MOTION),
            formatFlags(theatre(ScreenClass.Ultra4Dx, threeD = true)),
        )
    }

    @Test
    fun regularScreenShowsOnlySelectedFlags() {
        assertEquals(emptyList(), formatFlags(theatre(ScreenClass.Regular)))
        assertEquals(
            listOf(FormatFlag.THREE_D, FormatFlag.HFR, FormatFlag.MOTION),
            formatFlags(theatre(ScreenClass.Regular, threeD = true, hfr = true, dbox = true)),
        )
    }
}
