$ErrorActionPreference = 'Stop'
$stage = $env:DM_UPDATE_STAGE
$root = Join-Path $env:LOCALAPPDATA 'DeutschMeister'
$updates = Join-Path $root 'Updates'
$target = Join-Path $root 'Application'
$image = Join-Path $stage 'image'
$previous = Join-Path $root ('Previous-' + [Guid]::NewGuid().ToString('N'))
$exe = Join-Path $target 'DeutschMeister.exe'
$hadOld = $false
$movedNew = $false
try {
    if (-not ([IO.Path]::GetFullPath($stage).StartsWith([IO.Path]::GetFullPath($updates) + '\', [StringComparison]::OrdinalIgnoreCase))) { throw 'Invalid staging folder' }
    if (-not (Test-Path -LiteralPath (Join-Path $image 'DeutschMeister.exe') -PathType Leaf)) { throw 'Missing launcher' }
    $oldProcess = Get-Process -Id ([int]$env:DM_UPDATE_PID) -ErrorAction SilentlyContinue
    if ($oldProcess) { $oldProcess | Wait-Process -Timeout 45 -ErrorAction Stop }
    if (Test-Path -LiteralPath $target) {
        if (-not (Test-Path -LiteralPath $exe -PathType Leaf)) { throw 'Existing application directory is not recognized' }
        Move-Item -LiteralPath $target -Destination $previous
        $hadOld = $true
    }
    Move-Item -LiteralPath $image -Destination $target
    $movedNew = $true
    $new = Start-Process -FilePath $exe -WorkingDirectory $target -PassThru
    Start-Sleep -Seconds 5
    $new.Refresh()
    if ($new.HasExited) { throw 'New application failed to start' }
    try {
        $shell = New-Object -ComObject WScript.Shell
        foreach ($folder in 'DesktopDirectory','Programs') {
            $dir = [Environment]::GetFolderPath($folder)
            $link = $shell.CreateShortcut((Join-Path $dir 'DeutschMeister.lnk'))
            $link.TargetPath = $exe; $link.WorkingDirectory = $target; $link.IconLocation = "$exe,0"; $link.Save()
        }
    } catch { Write-Warning $_ }
    # Keep previous installations until the user explicitly chooses to remove them.
    # Never delete a user library or any previous application directory automatically.
    Write-Output 'Update completed.'
} catch {
    Write-Error $_ -ErrorAction Continue
    if ($movedNew -and (Test-Path -LiteralPath $target)) { Move-Item -LiteralPath $target -Destination (Join-Path $stage 'failed-image') -ErrorAction SilentlyContinue }
    if ($hadOld -and (Test-Path -LiteralPath $previous) -and -not (Test-Path -LiteralPath $target)) {
        Move-Item -LiteralPath $previous -Destination $target -ErrorAction SilentlyContinue
        if (Test-Path -LiteralPath $exe) { Start-Process -FilePath $exe -WorkingDirectory $target }
    }
    try { Add-Type -AssemblyName System.Windows.Forms; [System.Windows.Forms.MessageBox]::Show("Das Update konnte nicht installiert werden. Protokoll: $stage\install.log",'DeutschMeister') | Out-Null } catch {}
    exit 1
}
