$ErrorActionPreference = 'Stop'
$scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
$launcher = Get-Command py -ErrorAction SilentlyContinue
if ($launcher) {
    & py -3 -c 'import sys' *> $null
}
if ($launcher -and $LASTEXITCODE -eq 0) {
    & py -3 (Join-Path $scriptDirectory 'verify_local_source.py') @args
} elseif (Get-Command python -ErrorAction SilentlyContinue) {
    & python (Join-Path $scriptDirectory 'verify_local_source.py') @args
} else {
    Write-Error 'Python 3 is required to run source verification. Install Python 3.13.14 and repair the Windows py launcher registration.'
    exit 1
}
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
