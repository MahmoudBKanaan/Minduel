$ErrorActionPreference = 'Stop'
$scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
& python (Join-Path $scriptDirectory 'local_stack.py') stop @args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
