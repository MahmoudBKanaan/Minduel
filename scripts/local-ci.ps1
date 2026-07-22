$ErrorActionPreference = 'Stop'
$scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
$runner = Join-Path $scriptDirectory 'local_ci.py'
if (Get-Command python -ErrorAction SilentlyContinue) {
    & python $runner @args
} elseif (Get-Command py -ErrorAction SilentlyContinue) {
    & py -3.13 $runner @args
} else {
    Write-Error 'Python 3.13 is required. Install it or add python/py to PATH.'
    exit 2
}
exit $LASTEXITCODE
