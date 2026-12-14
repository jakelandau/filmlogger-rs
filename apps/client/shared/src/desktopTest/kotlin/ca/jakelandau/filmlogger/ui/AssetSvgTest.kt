package ca.jakelandau.filmlogger.ui

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.svg.SvgDecoder
import coil3.toBitmap
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap

/**
 * Regression checks for the bundled SVG assets on desktop.
 *
 * These are extracted to `file:///…` URLs and decoded by Coil through Skia.
 * `file:/…` (the form `File.toURI().toString()` returns) matches no fetcher and
 * renders nothing, which is easy to miss because a failed `AsyncImage` is
 * simply blank. Skia also ignores CSS `<style>` class rules, so the assets use
 * presentation attributes instead; the colour checks catch a regression to
 * black silhouettes.
 */
class AssetSvgTest {
    private val loader = ImageLoader.Builder(PlatformContext.INSTANCE)
        .components { add(SvgDecoder.Factory()) }
        .build()

    private fun decodeBitmap(asset: String): Bitmap = runBlocking {
        when (
            val result = loader.execute(
                ImageRequest.Builder(PlatformContext.INSTANCE)
                    .data(assetUrl(asset))
                    .build(),
            )
        ) {
            is SuccessResult -> result.image.toBitmap()
            is ErrorResult -> error("$asset failed to decode: ${result.throwable}")
            // ImageResult is sealed to Success/Error.
        }
    }

    private fun decode(asset: String): Pair<Int, Int> {
        val bitmap = decodeBitmap(asset)
        return bitmap.width to bitmap.height
    }

    private fun Bitmap.hasOpaquePixel(predicate: (r: Int, g: Int, b: Int) -> Boolean): Boolean {
        for (y in 0 until height) {
            for (x in 0 until width) {
                val color = getColor(x, y)
                if ((color ushr 24) and 0xFF == 0) continue
                val r = (color ushr 16) and 0xFF
                val g = (color ushr 8) and 0xFF
                val b = color and 0xFF
                if (predicate(r, g, b)) return true
            }
        }
        return false
    }

    @Test
    fun placeholderWithExplicitDimensionsDecodes() {
        val (width, height) = decode("cert-icons/not_rated.svg")
        assertTrue(width > 0 && height > 0, "not_rated decoded to $width x $height")
    }

    @Test
    fun viewBoxOnlyLogoDecodesToNonZeroSize() {
        val (width, height) = decode("tmdb-logo.svg")
        assertTrue(width > 0 && height > 0, "tmdb-logo decoded to $width x $height")
    }

    @Test
    fun tmdbLogoKeepsItsGradient() {
        val bitmap = decodeBitmap("tmdb-logo.svg")
        assertTrue(
            bitmap.hasOpaquePixel { r, g, b -> g > r + 30 && b > r + 30 },
            "tmdb-logo has no teal/blue pixels; it is probably rendering as a black silhouette",
        )
    }

    @Test
    fun viewBoxOnlyBoardSymbolDecodesToNonZeroSize() {
        val (width, height) = decode("cert-icons/official/ca_14a.svg")
        assertTrue(width > 0 && height > 0, "ca_14a decoded to $width x $height")
    }

    @Test
    fun officialIconsKeepTheirClassColours() {
        val belgian = decodeBitmap("cert-icons/official/be_14.svg")
        assertTrue(
            belgian.hasOpaquePixel { r, g, b -> r > 220 && g > 220 && b > 220 },
            "be_14 lost its white disc",
        )
        val quebec = decodeBitmap("cert-icons/official/ca_qc_13.svg")
        assertTrue(
            quebec.hasOpaquePixel { r, g, b -> r > 200 && g > 140 && b < 100 },
            "ca_qc_13 lost its yellow fill",
        )
    }

    @Test
    fun assetUrlUsesTheCanonicalThreeSlashForm() {
        assertTrue(assetUrl("tmdb-logo.svg").startsWith("file:///"))
    }
}
