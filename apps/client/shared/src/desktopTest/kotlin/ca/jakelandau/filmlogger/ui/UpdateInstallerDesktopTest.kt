package ca.jakelandau.filmlogger.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateInstallerDesktopTest {
    @Test
    fun flatpakSandboxDefersUpdatesToFlatpak() {
        assertEquals(
            UpdateManagement.FLATPAK,
            updateManagementFor("Linux", isFlatpak = true),
        )
    }

    @Test
    fun hostLinuxUsesTheBuiltInUpdater() {
        assertEquals(
            UpdateManagement.BUILT_IN,
            updateManagementFor("Linux", isFlatpak = false),
        )
    }

    @Test
    fun nonLinuxSandboxMarkerDoesNotDisableTheBuiltInUpdater() {
        assertEquals(
            UpdateManagement.BUILT_IN,
            updateManagementFor("Windows 11", isFlatpak = true),
        )
    }

    private val installer = File(
        "C:\\Users\\me\\AppData\\Local\\ca.jakelandau.filmlogger\\updates\\" +
            "filmlogger-v0.1.0-beta.13-windows-x64.exe",
    )

    @Test
    fun scriptWaitsForTheClientThenRunsTheInstallerSilently() {
        val script = windowsUpdateScript(installer)
        val lines = script.split("\r\n").filter { it.isNotEmpty() }

        assertEquals("@echo off", lines.first())
        assertTrue(lines.contains(":wait"))
        assertTrue(
            lines.contains(
                "tasklist /FI \"IMAGENAME eq FilmLogger.exe\" 2>nul | find /I \"FilmLogger.exe\" >nul",
            ),
        )
        val install = lines.indexOfFirst { it.startsWith("\"${installer.absolutePath}\"") }
        assertTrue(install >= 0)
        val log = File(installer.parentFile, "update.log").absolutePath
        assertEquals(
            "\"${installer.absolutePath}\" /VERYSILENT /SUPPRESSMSGBOXES /NORESTART " +
                "/CLOSEAPPLICATIONS /LOG=\"$log\"",
            lines[install],
        )
        assertFalse(script.contains("msiexec"))
    }

    @Test
    fun scriptRelaunchesThroughExplorerOnlyAfterASuccessfulInstall() {
        val script = windowsUpdateScript(installer)
        val lines = script.split("\r\n").filter { it.isNotEmpty() }
        val install = lines.indexOfFirst { it.startsWith("\"${installer.absolutePath}\"") }
        val successCheck = lines.indexOfFirst { it == "if errorlevel 1 goto done" }
        val relaunch = lines.indexOfFirst { it == "if defined app start \"\" explorer.exe \"%app%\"" }

        assertTrue(install >= 0)
        assertTrue(successCheck > install)
        assertTrue(relaunch > successCheck)
        assertTrue(script.contains("InstallLocation"))
        assertTrue(script.contains("reg query"))
        assertTrue(lines.contains(":done"))
        // Inno Setup stores InstallLocation with a trailing backslash; normalize
        // the path before handing it to Explorer or Explorer opens Documents.
        assertTrue(
            lines.contains(
                "    if /i \"%%A\"==\"InstallLocation\" for %%F in (\"%%C\\FilmLogger.exe\") " +
                    "do if exist \"%%~fF\" set \"app=%%~fF\"",
            ),
        )
    }
}
