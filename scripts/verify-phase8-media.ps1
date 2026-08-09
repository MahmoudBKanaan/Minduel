[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repositoryRoot = Split-Path -Parent $PSScriptRoot
$jdk25 = Join-Path $env:USERPROFILE '.jdks\temurin-25'

if (-not (Test-Path -LiteralPath (Join-Path $jdk25 'bin\java.exe'))) {
    throw "JDK 25 was not found at $jdk25. Run the root bootstrap command and retry."
}

docker version --format '{{.Server.Version}}' | Out-Null
if ($LASTEXITCODE -ne 0) {
    throw 'Docker Desktop is not running or its Linux engine is unavailable.'
}

$env:JAVA_HOME = $jdk25
$env:Path = "$jdk25\bin;$env:Path"

Push-Location (Join-Path $repositoryRoot 'backend')
try {
    & .\mvnw.cmd -pl battle -am '-Dtest=Phase8EncryptedMediaNetworkIntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }
} finally {
    Pop-Location
}
