$ErrorActionPreference = 'Stop'
$scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
& python (Join-Path $scriptDirectory 'local_stack.py') start @args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
