$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$resetScript = Join-Path $PSScriptRoot 'Mindwell app reset.ps1'
if (-not (Test-Path -LiteralPath $resetScript -PathType Leaf)) {
    Write-Host "Mindwell reset failed: the reset implementation is missing at '$resetScript'." -ForegroundColor Red
    exit 1
}

try {
    & $resetScript @args
    exit 0
} catch {
    # The implementation records the detailed diagnostic. Keep this wrapper's
    # output short so it remains readable when launched directly or by Explorer.
    Write-Host "Mindwell reset failed: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
