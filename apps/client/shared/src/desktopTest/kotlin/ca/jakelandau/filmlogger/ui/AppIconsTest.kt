package ca.jakelandau.filmlogger.ui

import kotlin.test.Test
import kotlin.test.assertTrue

/** Every bundled ImageVector icon path must parse and have a usable viewport. */
class AppIconsTest {
    @Test
    fun allBundledIconsParse() {
        val icons = listOf(
            AppIcons.Add,
            AppIcons.ArrowBack,
            AppIcons.FilmStrip,
            AppIcons.Filter,
            AppIcons.Hfr,
            AppIcons.Info,
            AppIcons.Motion,
            AppIcons.NavList,
            AppIcons.Search,
            AppIcons.Settings,
            AppIcons.ThreeD,
        )
        assertTrue(icons.all { it.defaultWidth.value > 0f && it.defaultHeight.value > 0f })
    }
}
