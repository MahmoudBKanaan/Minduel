$ErrorActionPreference = 'Stop'
$scriptDirectory = Split-Path -Parent $MyInvocation.MyCommand.Path
& python (Join-Path $scriptDirectory 'local_stack.py') status @args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
