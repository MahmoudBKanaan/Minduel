$ErrorActionPreference = 'Stop'
$scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
& python (Join-Path $scriptDirectory 'run.py') build-all @args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

