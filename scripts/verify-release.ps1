$ErrorActionPreference = 'Stop'
if ($args.Count -eq 1 -and $args[0] -eq '--help') {
    $scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
    & python (Join-Path $scriptDirectory 'run.py') verify-release --help
    exit $LASTEXITCODE
}
if ($args.Count -ne 1) {
    Write-Error 'usage: verify-release.ps1 <releaseId>'
    exit 2
}
$scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
& python (Join-Path $scriptDirectory 'run.py') verify-release $args[0]
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
