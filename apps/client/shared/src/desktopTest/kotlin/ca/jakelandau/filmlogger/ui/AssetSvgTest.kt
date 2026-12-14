package ca.jakelandau.filmlogger.ui

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.svg.SvgDecoder
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * Regression check for the bundled SVG assets on desktop.
 *
 * These are extracted to `file:///…` URLs and decoded by Coil through Skia.
 * `file:/…` (the form `File.toURI().toString()` returns) matches no fetcher and
 * renders nothing, which is easy to miss because a failed `AsyncImage` is
 * simply blank.
 */
class AssetSvgTest {
    private val loader = ImageLoader.Builder(PlatformContext.INSTANCE)
        .components { add(SvgDecoder.Factory()) }
        .build()

    private fun decode(asset: String): Pair<Int, Int> = runBlocking {
        when (
            val result = loader.execute(
                ImageRequest.Builder(PlatformContext.INSTANCE)
                    .data(assetUrl(asset))
                    .build(),
            )
        ) {
            is SuccessResult -> result.image.width to result.image.height
            is ErrorResult -> error("$asset failed to decode: ${result.throwable}")
            else -> error("$asset produced ${result::class.simpleName}")
        }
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
    fun viewBoxOnlyBoardSymbolDecodesToNonZeroSize() {
        val (width, height) = decode("cert-icons/official/ca_14a.svg")
        assertTrue(width > 0 && height > 0, "ca_14a decoded to $width x $height")
    }

    @Test
    fun assetUrlUsesTheCanonicalThreeSlashForm() {
        assertTrue(assetUrl("tmdb-logo.svg").startsWith("file:///"))
    }
}
