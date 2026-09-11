# Run with Windows PowerShell 5.1 or PowerShell 7. Does not start services or
# modify a device: imports only function definitions from the launcher AST.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$RepositoryRoot = Split-Path -Parent $PSScriptRoot
$errors = $null
$ast = [Management.Automation.Language.Parser]::ParseFile(
    (Join-Path $RepositoryRoot 'start-minduel.ps1'), [ref]$null, [ref]$errors)
if ($errors.Count) { throw ($errors | Out-String) }
$launcherSource = Get-Content -LiteralPath (Join-Path $RepositoryRoot 'start-minduel.ps1') -Raw
if ($launcherSource -notmatch "'reverse', 'tcp:8443', 'tcp:443'") {
    throw 'The launcher must configure the physical-device HTTPS reverse tunnel.'
}
if ($launcherSource -notmatch "'reverse', 'tcp:7880', 'tcp:7880'") {
    throw 'The launcher must configure the standard debug LiveKit reverse tunnel.'
}
if (-not $launcherSource.Contains("`$applicationId = 'com.minduel'")) {
    throw 'The launcher must target the canonical com.minduel app.'
}
if ($launcherSource -match 'com\.minduel\.lan|assembleLocalLanReviewDebug') {
    throw 'The launcher must not build or install the parallel LAN app.'
}
foreach ($required in @("SendKeys('+{F10}')", 'app-production-standardLayout-debug\.apk',
        'Creating monitor for project minduel-android targeting app com\.minduel\b', 'LiveEditConfiguration', "'AUTOMATIC'")) {
    if (-not $launcherSource.Contains($required)) {
        throw "Missing Android Studio/Live Edit contract: $required"
    }
}
$ast.FindAll({ param($node) $node -is [Management.Automation.Language.FunctionDefinitionAst] }, $false) |
    ForEach-Object { Invoke-Expression $_.Extent.Text }

$result = Invoke-Native 'powershell.exe' @('-NoProfile', '-Command', '[Console]::Error.WriteLine("expected failure"); exit 7')
if ($result.ExitCode -ne 7 -or $result.Output -notmatch 'expected failure') {
    throw 'Native stderr must preserve the exit code without throwing.'
}
$result = Invoke-Native 'powershell.exe' @('-NoProfile', '-Command', '[Console]::WriteLine("spaces and quotes"); exit 0')
if ($result.ExitCode -ne 0 -or $result.Output -ne 'spaces and quotes') { throw 'Argument quoting failed.' }
$timedOut = $false
try { Invoke-Native 'powershell.exe' @('-NoProfile', '-Command', 'Start-Sleep -Seconds 30') -TimeoutSeconds 1 | Out-Null }
catch { $timedOut = $_.Exception.Message -match 'timed out' }
if (-not $timedOut) { throw 'Native timeout did not stop the process.' }

# A retry must use native exit codes, including under $ErrorActionPreference=Stop.
$script:calls = 0
function Invoke-Native {
    param($FilePath, $ArgumentList, $TimeoutSeconds, $WorkingDirectory)
    $script:calls++
    return [pscustomobject]@{ ExitCode = [int]($script:calls -eq 1); Output = 'simulated transient failure' }
}
Invoke-Checked 'fake.exe' -Description 'Retry regression' -Attempts 2 -InitialDelaySeconds 0
if ($script:calls -ne 2) { throw 'Transient failure was not retried.' }

$adb = 'fake-adb.exe'
$selectedDevice = 'test-phone'
$applicationId = 'com.minduel'
function Invoke-Native { return $script:probe }
$script:probe = [pscustomobject]@{ ExitCode = 0; Output = 'package:com.minduel' }
if (-not (Test-AppInstalled)) { throw 'Installed app was not detected.' }
$script:probe = [pscustomobject]@{ ExitCode = 0; Output = 'package:com.minduel.other' }
if (Test-AppInstalled) { throw 'Package matching must be exact.' }
$script:probe = [pscustomobject]@{ ExitCode = 1; Output = 'device offline' }
$failedClosed = $false
try { Test-AppInstalled | Out-Null } catch { $failedClosed = $true }
if (-not $failedClosed) { throw 'A transport failure was mistaken for an absent app.' }

$docker = 'fake-docker.exe'
$healthyContainers = @(
    'admin-web', 'backend', 'coturn', 'grafana', 'livekit', 'loki', 'mail-capture',
    'otel-collector', 'postgres', 'prometheus', 'redis', 'reverse-proxy'
) | ForEach-Object { "minduel-local-$_-1|Up 1 minute (healthy)" }
$script:probe = [pscustomobject]@{ ExitCode = 0; Output = $healthyContainers -join "`n" }
if (-not (Test-RunningStackHealthy)) { throw 'A complete healthy stack was not reused.' }
$script:probe = [pscustomobject]@{ ExitCode = 0; Output = ($healthyContainers | Select-Object -Skip 1) -join "`n" }
if (Test-RunningStackHealthy) { throw 'An incomplete stack was mistaken for a healthy one.' }

Write-Host 'PASS: native stderr, quoting, timeout, retries, package/stack detection, canonical app targeting, Android Studio Run, and Live Edit verification.'
