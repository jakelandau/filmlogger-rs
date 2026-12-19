package ca.jakelandau.filmlogger.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RendererChoiceTest {
    @Test
    fun fractionalWindowsScalingUsesOpenGl() {
        assertEquals("OPENGL", chooseRenderer(null, "Windows 11", 1.25))
    }

    @Test
    fun otherFractionalWindowsScalingUsesOpenGl() {
        assertEquals("OPENGL", chooseRenderer(null, "Windows 11", 1.5))
    }

    @Test
    fun integerWindowsScalingKeepsSkikoDefault() {
        assertNull(chooseRenderer(null, "Windows 11", 1.0))
        assertNull(chooseRenderer(null, "Windows 11", 2.0))
    }

    @Test
    fun explicitOverrideWins() {
        assertEquals("DIRECT3D", chooseRenderer("direct3d", "Windows 11", 1.25))
    }

    @Test
    fun otherPlatformsKeepSkikoDefault() {
        assertNull(chooseRenderer(null, "Linux", 1.25))
    }
}
