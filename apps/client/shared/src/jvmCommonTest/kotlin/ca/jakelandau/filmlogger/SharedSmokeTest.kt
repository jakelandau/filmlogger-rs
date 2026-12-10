package ca.jakelandau.filmlogger

import kotlin.test.Test
import kotlin.test.assertTrue

class SharedSmokeTest {
    @Test
    fun platformNameIsNotEmpty() {
        assertTrue(platformName().isNotBlank())
    }
}
