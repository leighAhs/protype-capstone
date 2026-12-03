$ErrorActionPreference = 'Stop'

$appPath = [System.IO.Path]::GetFullPath(
    (Join-Path $PSScriptRoot 'AlmedaOptical\AlmedaOptical.exe'))
$processes = @(
    Get-CimInstance -ClassName Win32_Process -Filter "Name = 'AlmedaOptical.exe'" |
        Where-Object { $_.ExecutablePath -and $_.ExecutablePath -eq $appPath }
)

if ($processes.Count -eq 0) {
    Write-Host 'Almeda Optical is not running.'
    exit 0
}

foreach ($process in $processes) {
    Stop-Process -Id $process.ProcessId -ErrorAction Stop
}

Write-Host 'Almeda Optical has been stopped.'
