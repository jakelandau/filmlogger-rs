package ca.jakelandau.filmlogger.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Every bundled cert SVG must be listed in the attribution manifest. */
class AssetAttributionTest {
    private fun certIconsDir(): File {
        val candidates = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .map { File(it, "apps/client/shared/src/jvmCommonMain/resources/assets/cert-icons") }
            .plus(File("src/jvmCommonMain/resources/assets/cert-icons"))
        return candidates.firstOrNull { it.isDirectory }
            ?: error("could not locate cert-icons assets from ${System.getProperty("user.dir")}")
    }

    @Test
    fun everyCertAssetIsInAttributionManifest() {
        val root = certIconsDir()
        val manifest = File(root, "ATTRIBUTION.md").readText()
        val files = root.walkTopDown()
            .filter { it.isFile && it.extension == "svg" }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .toList()
        assertTrue(files.isNotEmpty(), "no SVG assets found under $root")
        val missing = files.filter { "`$it`" !in manifest }
        assertTrue(missing.isEmpty(), "assets missing from ATTRIBUTION.md: $missing")
    }

    @Test
    fun manifestRecordsProjectAuthoredPlaceholderAndTmdbLogo() {
        val manifest = File(certIconsDir(), "ATTRIBUTION.md").readText()
        assertTrue("`not_rated.svg`" in manifest)
        assertTrue("`../tmdb-logo.svg`" in manifest)
        assertTrue("AGPL-3.0-or-later" in manifest)
    }

    @Test
    fun manifestHasVerifiedProvenanceAndBundledCircleFlagsLicense() {
        val root = certIconsDir()
        val manifest = File(root, "ATTRIBUTION.md").readText()
        assertTrue("pending verification" !in manifest.lowercase(), "attribution manifest has unresolved entries")
        assertTrue("HatScripts/circle-flags" in manifest)
        assertTrue("CIRCLE_FLAGS_LICENSE.md" in manifest)
        val license = File(root, "CIRCLE_FLAGS_LICENSE.md").readText()
        assertTrue("MIT License" in license)
        assertTrue("HatScripts" in license)
    }
}
