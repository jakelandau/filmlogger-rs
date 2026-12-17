; FilmLogger Windows installer (Inno Setup 6.7+/7).
; Build with: :desktopApp:packageWindowsInstaller (passes the /D defines below).

#ifndef AppVersion
  #define AppVersion "0.1.0"
#endif
#ifndef NumericVersion
  #define NumericVersion "0.1.0.0"
#endif
#ifndef SourceDir
  #error SourceDir define is required
#endif
#if SourceDir == ""
  #error SourceDir must not be empty
#endif
#ifndef OutputDir
  #error OutputDir define is required
#endif
#if OutputDir == ""
  #error OutputDir must not be empty
#endif
#ifndef OutputBaseFilename
  #define OutputBaseFilename "filmlogger-" + AppVersion + "-windows-x64"
#endif
#ifndef SetupIcon
  #error SetupIcon define is required
#endif

#ifdef Arm64
  #define ArchAllowed "arm64"
  #define ArchInstallMode "arm64"
#else
  #define ArchAllowed "x64compatible and not arm64"
  #define ArchInstallMode "x64compatible"
#endif

#define AppId "6F2C5B3D-5C1E-4F2A-9B7E-2F6A1D8C4E90"

[Setup]
AppId={#AppId}
AppName=FilmLogger
AppVersion={#AppVersion}
AppVerName=FilmLogger
AppPublisher=Jakelandau
AppPublisherURL=https://github.com/jakelandau/filmlogger-rs
AppSupportURL=https://github.com/jakelandau/filmlogger-rs/issues
AppUpdatesURL=https://github.com/jakelandau/filmlogger-rs/releases
AppComments=FilmLogger installer built with Inno Setup (https://jrsoftware.org/isinfo.php)
DefaultDirName={autopf}\FilmLogger
DefaultGroupName=FilmLogger
DisableProgramGroupPage=yes
PrivilegesRequired=admin
ArchitecturesAllowed={#ArchAllowed}
ArchitecturesInstallIn64BitMode={#ArchInstallMode}
OutputDir={#OutputDir}
OutputBaseFilename={#OutputBaseFilename}
SetupIconFile={#SetupIcon}
UninstallDisplayIcon={app}\FilmLogger.exe
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
CloseApplications=yes
RestartApplications=no
VersionInfoVersion={#NumericVersion}
VersionInfoCompany=Jakelandau
VersionInfoDescription=FilmLogger installer
VersionInfoProductName=FilmLogger
VersionInfoProductVersion={#NumericVersion}

[Files]
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion overwritereadonly recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\FilmLogger"; Filename: "{app}\FilmLogger.exe"; WorkingDir: "{app}"

[Registry]
Root: HKLM; Subkey: "Software\Microsoft\Windows\CurrentVersion\Uninstall\{#AppId}_is1"; ValueType: string; ValueName: "InstallLocation"; ValueData: "{app}"; Flags: uninsdeletevalue

[Run]
Filename: "{app}\FilmLogger.exe"; Description: "{cm:LaunchProgram,FilmLogger}"; Flags: nowait postinstall skipifsilent runasoriginaluser
