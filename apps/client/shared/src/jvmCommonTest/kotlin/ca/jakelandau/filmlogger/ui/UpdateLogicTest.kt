package ca.jakelandau.filmlogger.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateLogicTest {
    @Test
    fun comparesSemanticVersionsNumerically() {
        assertTrue(UpdateLogic.isNewer("0.2.0", "0.1.9"))
        assertTrue(UpdateLogic.isNewer("v1.0.0", "0.9.9"))
        assertFalse(UpdateLogic.isNewer("0.1.0", "0.1.0"))
        assertFalse(UpdateLogic.isNewer("0.1.0", "0.1.1"))
    }
}
