[Setup]
AppId=DeutschMeister.Desktop
AppName=DeutschMeister
AppVersion={#GetEnv("DM_VERSION_NAME")}
DefaultDirName={localappdata}\DeutschMeister\Application
DisableDirPage=yes
UsePreviousAppDir=no
PrivilegesRequired=lowest
UninstallFilesDir={localappdata}\DeutschMeister\Setup
OutputDir=..\release
OutputBaseFilename=DeutschMaster-Setup
SetupIconFile=dm_teeth.ico
UninstallDisplayIcon={app}\DeutschMeister.exe
Compression=lzma2/fast
SolidCompression=yes
WizardStyle=modern
[Languages]
Name: "de"; MessagesFile: "compiler:Languages\German.isl"
[Files]
Source: "build\compose\binaries\main\app\DeutschMeister\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
[Icons]
Name: "{userdesktop}\DeutschMeister"; Filename: "{app}\DeutschMeister.exe"; WorkingDir: "{app}"
Name: "{userprograms}\DeutschMeister"; Filename: "{app}\DeutschMeister.exe"; WorkingDir: "{app}"
[Run]
Filename: "{app}\DeutschMeister.exe"; WorkingDir: "{app}"; Description: "DeutschMeister starten"; Flags: postinstall nowait skipifsilent
