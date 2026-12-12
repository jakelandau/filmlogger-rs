package ca.jakelandau.filmlogger.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Small monochrome icons that used to be Android vector drawables.
 *
 * Shared as `ImageVector`s so the same artwork renders on Android and desktop
 * and `Icon(tint = …)` works on both.
 */
object AppIcons {
    val FilmStrip: ImageVector = vector(
        "M18,3v2h-2V3H8v2H6V3H4v18h2v-2h2v2h8v-2h2v2h2V3h-2zM8,17H6v-2h2v2zM8,13H6v-2h2v2z" +
            "M8,9H6V7h2v2zM18,17h-2v-2h2v2zM18,13h-2v-2h2v2zM18,9h-2V7h2v2z",
    )

    val Filter: ImageVector = vector(
        "M10,18h4v-2h-4v2zM3,6v2h18V6H3zM6,13h12v-2H6v2z",
    )

    val ThreeD: ImageVector = vector(
        "M2,9h7l3,3 3,-3h7v6h-7l-3,-3 -3,3H2z",
    )

    val Hfr: ImageVector = ImageVector.Builder(
        name = "Hfr",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
        .addPath(
            PathParser().parsePathString("M3.5,14a8.5,8.5 0 0,1 17,0").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        )
        .addPath(
            PathParser().parsePathString("M12,14l4.5,-6.5").toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
        )
        .addPath(
            PathParser().parsePathString("M12,13.5a1.5,1.5 0 1,0 0,3a1.5,1.5 0 0,0 0,-3z").toNodes(),
            fill = SolidColor(Color.Black),
        )
        .build()

    val Motion: ImageVector = ImageVector.Builder(
        name = "Motion",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
        .addPath(
            PathParser().parsePathString("M7,4h10a2,2 0 0,1 2,2v6H5V6a2,2 0 0,1 2,-2z").toNodes(),
            fill = SolidColor(Color.Black),
        )
        .addPath(
            PathParser().parsePathString("M3,12h18v5H3z").toNodes(),
            fill = SolidColor(Color.Black),
        )
        .addPath(
            PathParser().parsePathString("M6,19h3v2H6zM15,19h3v2h-3z").toNodes(),
            fill = SolidColor(Color.Black),
        )
        .build()

    private fun vector(pathData: String): ImageVector = ImageVector.Builder(
        name = "FilmLoggerIcon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        PathParser().parsePathString(pathData).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
}
