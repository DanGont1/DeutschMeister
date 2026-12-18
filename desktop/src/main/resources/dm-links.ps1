$ErrorActionPreference = 'Stop'
$exe = $env:DM_LINK_EXE
if (!(Test-Path -LiteralPath $exe -PathType Leaf)) { throw 'Launcher missing' }
$shell = New-Object -ComObject WScript.Shell
foreach ($folder in 'DesktopDirectory','Programs') {
    try {
        $dir = [Environment]::GetFolderPath($folder)
        $link = $shell.CreateShortcut((Join-Path $dir 'DeutschMeister.lnk'))
        $link.TargetPath = $exe
        $link.WorkingDirectory = Split-Path -LiteralPath $exe
        $link.IconLocation = "$exe,0"
        $link.Save()
    } catch { Write-Warning $_; $failed = $true }
}
if ($failed) { exit 1 }
