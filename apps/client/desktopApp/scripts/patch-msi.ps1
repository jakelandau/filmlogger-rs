param(
    [Parameter(Mandatory = $true)]
    [string]$MsiDir
)

# Adds a checked-by-default "Launch FilmLogger" checkbox to jpackage's MSI
# exit dialog. jpackage's WiX UI fragment already defines the optional checkbox
# (shown when WIXUI_EXITDIALOGOPTIONALCHECKBOXTEXT is set and NOT Installed)
# but does not wire any custom action to it, so the rows are added to the
# built MSI database. Runs after packageMsi on Windows and is idempotent.

$ErrorActionPreference = 'Stop'

$msi = Get-ChildItem -Path $MsiDir -Filter '*.msi' -File | Select-Object -First 1
if (-not $msi) {
    throw "No MSI package found in $MsiDir"
}

$installer = New-Object -ComObject WindowsInstaller.Installer
$db = $installer.OpenDatabase($msi.FullName, 1)  # transact mode

function Get-Scalar {
    param($Database, [string]$Sql)
    $view = $Database.OpenView($Sql)
    [void]$view.Execute()
    $record = $view.Fetch()
    $value = $null
    if ($null -ne $record) { $value = [string]$record.StringData(1) }
    [void]$view.Close()
    return $value
}

function Invoke-Sql {
    param($Database, [string]$Sql)
    $view = $Database.OpenView($Sql)
    [void]$view.Execute()
    [void]$view.Close()
}

try {
    $already = Get-Scalar $db 'SELECT `Value` FROM `Property` WHERE `Property` = ''WIXUI_EXITDIALOGOPTIONALCHECKBOXTEXT'''
    if (-not [string]::IsNullOrEmpty($already)) {
        Write-Host "MSI launch option already present in $($msi.Name)"
        return
    }

    # Shows the ExitDialog OptionalCheckBox (ControlCondition: Show when the
    # text property is set and NOT Installed) and checks it by default.
    Invoke-Sql $db 'INSERT INTO `Property` (`Property`, `Value`) VALUES (''WIXUI_EXITDIALOGOPTIONALCHECKBOXTEXT'', ''Launch FilmLogger'')'
    Invoke-Sql $db 'INSERT INTO `Property` (`Property`, `Value`) VALUES (''WIXUI_EXITDIALOGOPTIONALCHECKBOX'', ''1'')'

    # Type 34 (EXE from a formatted path, working directory = INSTALLDIR) plus
    # Continue (64) and Async (128) so the installer does not wait for the app.
    Invoke-Sql $db 'INSERT INTO `CustomAction` (`Action`, `Type`, `Source`, `Target`) VALUES (''LaunchFilmLogger'', 226, ''INSTALLDIR'', ''"[INSTALLDIR]FilmLogger.exe"'')'

    # Publish the launch on Finish before the EndDialog event (Ordering 999).
    Invoke-Sql $db 'INSERT INTO `ControlEvent` (`Dialog_`, `Control_`, `Event`, `Argument`, `Condition`, `Ordering`) VALUES (''ExitDialog'', ''Finish'', ''DoAction'', ''LaunchFilmLogger'', ''WIXUI_EXITDIALOGOPTIONALCHECKBOX = 1 AND NOT Installed'', 100)'

    $db.Commit()
    Write-Host "Patched $($msi.Name) with the Launch FilmLogger checkbox"
} catch {
    throw
}
