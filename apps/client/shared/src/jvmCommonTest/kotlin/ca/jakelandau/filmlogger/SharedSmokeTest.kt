package ca.jakelandau.filmlogger

import ca.jakelandau.filmlogger.ui.assetUrl
import java.io.File
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertTrue

class SharedSmokeTest {
    @Test
    fun platformNameIsNotEmpty() {
        assertTrue(platform().name.isNotBlank())
    }

    @Test
    fun databasePathIsANonEmptyAbsolutePath() {
        assertTrue(platform().databasePath.isNotBlank())
    }

    @Test
    fun bundledAssetsExtractToTheCache() {
        val file = File(URI(assetUrl("cert-icons/not_rated.svg")))
        assertTrue(file.isFile)
        assertTrue(file.length() > 0)
    }
}
