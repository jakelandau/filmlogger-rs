package ca.jakelandau.filmlogger.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Small monochrome icons bundled as `ImageVector` path data.
 *
 * Shared so the same artwork renders on Android and desktop and
 * `Icon(tint = …)` works on both without a Material Icons Extended dependency.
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

    val Add: ImageVector = vector(
        "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z",
    )

    val ArrowBack: ImageVector = vector(
        "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z",
    )

    val Info: ImageVector = vector(
        "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2z" +
            "M13,17h-2v-6h2v6zM13,9h-2V7h2v2z",
    )

    val NavList: ImageVector = vector(
        "M3,13h2v-2H3v2zM3,17h2v-2H3v2zM3,9h2V7H3v2zM7,13h14v-2H7v2z" +
            "M7,17h14v-2H7v2zM7,7v2h14V7H7z",
    )

    val Search: ImageVector = vector(
        "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3" +
            "S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99" +
            "L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 11.99,14 9.5,14z",
    )

    val Settings: ImageVector = vector(
        "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94 0,-0.32 -0.02,-0.64 -0.07,-0.94" +
            "l2.03,-1.58c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 " +
            "-0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81" +
            "c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35" +
            "C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87" +
            "C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94" +
            "l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22" +
            "l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84" +
            "c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96" +
            "c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61L19.14,12.94z" +
            "M12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6 3.6,1.62 3.6,3.6 -1.62,3.6 -3.6,3.6z",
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
