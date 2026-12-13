; Inno Setup script for the Stackpad Windows installer.
; Built by .github/workflows/desktop-release.yml, which passes /DAppVersion=<version> and
; /DExePath=<path to stackpad.exe>.

#ifndef AppVersion
  #define AppVersion "0.0.0"
#endif
#ifndef ExePath
  #define ExePath "stackpad.exe"
#endif

[Setup]
AppId={{6F1D2A53-9C0B-4B1E-8E55-5A7C3D2B9A41}
AppName=Stackpad
AppVersion={#AppVersion}
AppPublisher=Stackpad
AppPublisherURL=https://github.com/mastah123/stackpad
DefaultDirName={autopf}\Stackpad
DefaultGroupName=Stackpad
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
OutputBaseFilename=Stackpad-Setup
Compression=lzma2
SolidCompression=yes
ArchitecturesInstallIn64BitMode=x64compatible
UninstallDisplayName=Stackpad
WizardStyle=modern
SetupIconFile=..\crates\stackpad-app\assets\icon.ico
UninstallDisplayIcon={app}\stackpad.exe

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"; Flags: unchecked

[Files]
Source: "{#ExePath}"; DestDir: "{app}"; DestName: "stackpad.exe"; Flags: ignoreversion

[Icons]
Name: "{autoprograms}\Stackpad"; Filename: "{app}\stackpad.exe"
Name: "{autodesktop}\Stackpad"; Filename: "{app}\stackpad.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\stackpad.exe"; Description: "Start Stackpad"; Flags: nowait postinstall skipifsilent
