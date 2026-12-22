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

    @Test
    fun stableOutranksPrereleaseOfTheSameCoreVersion() {
        assertTrue(UpdateLogic.isNewer("0.1.0", "0.1.0-beta.1"))
        assertTrue(UpdateLogic.isNewer("0.1.0", "0.1.0-rc.5"))
        assertFalse(UpdateLogic.isNewer("0.1.0-beta.1", "0.1.0"))
        assertFalse(UpdateLogic.isNewer("0.1.0-rc.5", "0.1.0"))
    }

    @Test
    fun comparesPrereleaseIdentifiers() {
        assertTrue(UpdateLogic.isNewer("0.1.0-beta.2", "0.1.0-beta.1"))
        assertTrue(UpdateLogic.isNewer("0.1.0-beta.10", "0.1.0-beta.2"))
        assertTrue(UpdateLogic.isNewer("0.1.0-beta.1", "0.1.0-alpha.1"))
        assertTrue(UpdateLogic.isNewer("0.1.0-rc.1", "0.1.0-beta.9"))
        assertFalse(UpdateLogic.isNewer("0.1.0-alpha.1", "0.1.0-beta.1"))
    }

    @Test
    fun comparesNumericAndAlphanumericPrereleaseIdentifiers() {
        assertFalse(UpdateLogic.isNewer("0.1.0-beta.2", "0.1.0-beta.alpha"))
        assertTrue(UpdateLogic.isNewer("0.1.0-beta.alpha", "0.1.0-beta.2"))
    }

    @Test
    fun ignoresBuildMetadata() {
        assertFalse(UpdateLogic.isNewer("0.1.0+2", "0.1.0+1"))
        assertFalse(UpdateLogic.isNewer("0.1.0-beta.1+2", "0.1.0-beta.1+1"))
    }
}
