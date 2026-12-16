package ca.jakelandau.filmlogger.ui

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateInstallerDesktopTest {
    private val msi = File(
        "C:\\Users\\me\\AppData\\Local\\ca.jakelandau.filmlogger\\updates\\" +
            "filmlogger-v0.1.0-beta.4-windows-x64.msi",
    )
    private val product = "{6D41098D-7601-3D86-984E-89EB7EA78918}"

    @Test
    fun scriptWaitsForTheClientThenReplacesTheInstalledProduct() {
        val script = windowsUpdateScript(msi, listOf(product))
        val lines = script.split("\r\n").filter { it.isNotEmpty() }

        assertEquals("@echo off", lines.first())
        assertTrue(lines.contains(":wait"))
        assertTrue(
            lines.contains(
                "tasklist /FI \"IMAGENAME eq FilmLogger.exe\" 2>nul | find /I \"FilmLogger.exe\" >nul",
            ),
        )
        val uninstall = lines.indexOfFirst { it.startsWith("msiexec /x") }
        val install = lines.indexOfFirst { it.startsWith("msiexec /i") }
        assertTrue(uninstall >= 0 && install > uninstall)

        val log = File(msi.parentFile, "update.log").absolutePath
        assertEquals("msiexec /x $product /passive /norestart /l*v+ \"$log\"", lines[uninstall])
        assertEquals("msiexec /i \"${msi.absolutePath}\" /passive /norestart /l*v+ \"$log\"", lines[install])
    }

    @Test
    fun scriptRelaunchesThroughExplorerOnlyAfterASuccessfulInstall() {
        val script = windowsUpdateScript(msi, listOf(product))
        val lines = script.split("\r\n").filter { it.isNotEmpty() }
        val install = lines.indexOfFirst { it.startsWith("msiexec /i") }
        val successCheck = lines.indexOfFirst { it == "if errorlevel 1 goto done" }
        val relaunch = lines.indexOfFirst { it == "if defined app start \"\" explorer.exe \"%app%\"" }

        assertTrue(install >= 0)
        assertTrue(successCheck > install)
        assertTrue(relaunch > successCheck)
        assertTrue(script.contains("InstallLocation"))
        assertTrue(script.contains("reg query"))
        assertTrue(lines.contains(":done"))
    }

    @Test
    fun scriptInstallsDirectlyWhenNoProductIsRegistered() {
        val script = windowsUpdateScript(msi, emptyList())
        assertFalse(script.contains("msiexec /x"))
        assertTrue(script.contains("msiexec /i \"${msi.absolutePath}\" /passive /norestart"))
    }

    @Test
    fun productCodesComeOnlyFromFilmLoggerGuidKeys() {
        val output = """
            HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall\$product
                Comments    REG_SZ    FilmLogger desktop client
                InstallLocation    REG_SZ    C:\Program Files\FilmLogger\
                DisplayName    REG_SZ    FilmLogger

            HKEY_CURRENT_USER\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall\FilmLogger
                DisplayName    REG_SZ    FilmLogger
                UninstallString    REG_SZ    "C:\Users\me\AppData\Local\FilmLogger\uninstall.exe"

            HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall\{AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEEE}
                DisplayName    REG_SZ    Something Else
        """.trimIndent()

        assertEquals(listOf(product), filmLoggerProductCodes(output))
    }

    @Test
    fun duplicateProductCodesAreRemoved() {
        val output = """
            HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall\$product
                DisplayName    REG_SZ    FilmLogger
            HKEY_LOCAL_MACHINE\SOFTWARE\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall\$product
                DisplayName    REG_SZ    FilmLogger
        """.trimIndent()

        assertEquals(listOf(product), filmLoggerProductCodes(output))
    }
}
