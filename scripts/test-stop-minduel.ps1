# Imports function definitions only; never shuts down real services or devices.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$RepositoryRoot = Split-Path -Parent $PSScriptRoot
$parseErrors = $null
$ast = [Management.Automation.Language.Parser]::ParseFile(
    (Join-Path $RepositoryRoot 'stop-minduel.ps1'), [ref]$null, [ref]$parseErrors)
if ($parseErrors.Count) { throw ($parseErrors | Out-String) }
$ast.FindAll({ param($node) $node -is [Management.Automation.Language.FunctionDefinitionAst] }, $false) |
    ForEach-Object { Invoke-Expression $_.Extent.Text }

function Assert { param($Condition, [string]$Message); if (-not $Condition) { throw $Message } }
$ShutdownAttempts = 2
$GracePeriodSeconds = 1
$LockWaitSeconds = 0
$Serial = ''
$result = Invoke-Native 'powershell.exe' @('-NoProfile', '-Command', '[Console]::Error.WriteLine("expected failure"); exit 7')
Assert ($result.ExitCode -eq 7 -and $result.Output -eq 'expected failure') 'Native stderr lost exit code.'
$result = Invoke-Native 'powershell.exe' @('-NoProfile', '-Command', '[Console]::WriteLine("spaces and quotes")')
Assert ($result.ExitCode -eq 0 -and $result.Output -eq 'spaces and quotes') 'Native argument quoting failed.'
$timedOut = $false
try { Invoke-Native 'powershell.exe' @('-NoProfile', '-Command', 'Start-Sleep -Seconds 30') -TimeoutSeconds 1 | Out-Null }
catch { $timedOut = $_.Exception.Message -match 'timed out' }
Assert $timedOut 'Native process did not time out.'

$temporaryRoot = Join-Path ([IO.Path]::GetTempPath()) ("minduel-stop-test-" + [Guid]::NewGuid().ToString('N'))
$null = New-Item -ItemType Directory -Path $temporaryRoot
try {
    $lockPath = Join-Path $temporaryRoot 'launcher.lock'
    $held = Open-LifecycleLock $lockPath
    try {
        $locked = $false
        try { $unexpectedLock = Open-LifecycleLock $lockPath; $unexpectedLock.Dispose() } catch { $locked = $true }
        Assert $locked 'Shutdown must respect the startup lock.'
    } finally { $held.Dispose() }
    $reopened = Open-LifecycleLock $lockPath
    $reopened.Dispose()

    $RepositoryRoot = $temporaryRoot
    $missingConfig = $false
    try { Get-ComposeStopArguments | Out-Null } catch { $missingConfig = $true }
    Assert $missingConfig 'Missing configuration should activate fallback.'
    Set-Content -LiteralPath (Join-Path $temporaryRoot '.env.local') -Value 'MINDUEL_NETWORK_PROFILE=lan'
    $null = New-Item -ItemType Directory -Path (Join-Path $temporaryRoot 'build')
    Set-Content -LiteralPath (Join-Path $temporaryRoot 'build/local-admin-web-dev.enabled') -Value ''
    $arguments = @(Get-ComposeStopArguments)
    Assert (($arguments -join ' ') -match 'compose.admin-dev.yaml') 'Development override not preserved.'
    Assert ($arguments -contains 'down' -and $arguments -notcontains '--volumes' -and $arguments -notcontains '-v') 'Shutdown must preserve volumes.'
    Set-Content -LiteralPath (Join-Path $temporaryRoot '.env.local') -Value 'MINDUEL_NETWORK_PROFILE="emulator" # test'
    Assert ((@(Get-ComposeStopArguments) -join ' ') -match 'compose.emulator.yaml') 'Quoted emulator profile not parsed.'

    # Every mocked native call must consume an exact expected command in order.
    function Start-Sleep { param($Seconds, $Milliseconds) }
    function Set-Responses {
        param([object[]]$Items)
        $script:responses = New-Object 'System.Collections.Generic.Queue[object]'
        foreach ($item in $Items) { $script:responses.Enqueue($item) }
    }
    function Response {
        param([string]$Command, [string]$Output = '', [int]$ExitCode = 0, [string]$Failure = '')
        [pscustomobject]@{ Command = $Command; Output = $Output; ExitCode = $ExitCode; Failure = $Failure }
    }
    function Invoke-Native {
        param($FilePath, $ArgumentList, $TimeoutSeconds, $WorkingDirectory)
        Assert ($script:responses.Count -gt 0) "Unexpected native call: $ArgumentList"
        $expected = $script:responses.Dequeue()
        Assert (($ArgumentList -join ' ') -eq $expected.Command) "Expected '$($expected.Command)', got '$ArgumentList'."
        if ($expected.Failure) { throw $expected.Failure }
        return [pscustomobject]@{ ExitCode = $expected.ExitCode; Output = $expected.Output }
    }
    function Assert-Consumed { Assert ($script:responses.Count -eq 0) 'Expected commands were not executed.' }

    Set-Responses @((Response 'version' -Failure 'transient timeout'), (Response 'version' 'recovered'))
    Assert ((Invoke-Retry 'fake-docker.exe' @('version')).Output -eq 'recovered') 'Exception retry failed.'
    Assert-Consumed
    Set-Responses @((Response 'version' 'temporary failure' 1), (Response 'version' 'recovered'))
    Assert ((Invoke-Retry 'fake-docker.exe' @('version')).Output -eq 'recovered') 'Nonzero exit retry failed.'
    Assert-Consumed
    $ShutdownAttempts = 1
    $all = 'ps --all --filter label=com.docker.compose.project=minduel-local --format {{.ID}}'
    $running = 'ps --filter label=com.docker.compose.project=minduel-local --format {{.ID}}'
    $compose = @(Get-ComposeStopArguments) -join ' '
    Set-Responses @((Response $all))
    Assert (Stop-Services 'fake-docker.exe') 'Already-stopped stack should succeed.'
    Assert-Consumed

    Set-Responses @((Response $all 'aaaaaaaaaaaa'), (Response $compose), (Response $running), (Response $running))
    Assert (Stop-Services 'fake-docker.exe') 'Normal Compose shutdown failed.'
    Assert-Consumed

    Set-Responses @(
        (Response $all "aaaaaaaaaaaa`nbbbbbbbbbbbb"), (Response $compose 'Compose unavailable' 1),
        (Response $running "aaaaaaaaaaaa`nbbbbbbbbbbbb"),
        (Response 'inspect --format {{.State.Paused}} aaaaaaaaaaaa' 'true'),
        (Response 'unpause aaaaaaaaaaaa'), (Response 'stop --time 1 aaaaaaaaaaaa' 'stop failed' 1),
        (Response 'inspect --format {{.State.Paused}} bbbbbbbbbbbb' 'false'),
        (Response 'stop --time 1 bbbbbbbbbbbb'), (Response $running 'aaaaaaaaaaaa'))
    Assert (-not (Stop-Services 'fake-docker.exe')) 'Remaining container must fail verification.'
    Assert-Consumed

    # No Compose configuration: still stop only the labelled inventory.
    Remove-Item -LiteralPath (Join-Path $temporaryRoot '.env.local')
    Set-Responses @((Response $all 'aaaaaaaaaaaa'), (Response $running 'aaaaaaaaaaaa'),
        (Response 'inspect --format {{.State.Paused}} aaaaaaaaaaaa' 'false'),
        (Response 'stop --time 1 aaaaaaaaaaaa'), (Response $running))
    Assert (Stop-Services 'fake-docker.exe') 'Configuration-independent fallback failed.'
    Assert-Consumed

    Set-Responses @((Response $all 'daemon unavailable' 1))
    $unverified = $false
    try { Stop-Services 'fake-docker.exe' | Out-Null } catch { $unverified = $true }
    Assert $unverified 'Unavailable Docker must not report successful shutdown.'
    Assert-Consumed
    Set-Responses @((Response $all 'untrusted; command'))
    $invalidInventory = $false
    try { Get-ProjectContainers 'fake-docker.exe' | Out-Null } catch { $invalidInventory = $true }
    Assert $invalidInventory 'Unexpected inventory must fail closed.'
    Assert-Consumed

    Set-Responses @((Response 'devices -l' 'List of devices attached'))
    Assert (Stop-Android 'fake-adb.exe') 'No attached device should be a normal skip.'
    Assert-Consumed
    $Serial = 'missing'
    Set-Responses @((Response 'devices -l' 'List of devices attached'))
    Assert (-not (Stop-Android 'fake-adb.exe')) 'Explicit missing serial must be reported.'
    Assert-Consumed
    $Serial = ''
    Set-Responses @(
        (Response 'devices -l' "List of devices attached`nphone1 device model:test`nphone2 device`nphone3 unauthorized"),
        (Response '-s phone1 shell am force-stop com.minduel' 'device failed' 1),
        (Response '-s phone1 reverse --list' "UsbFfs tcp:8088 tcp:8088`nUsbFfs tcp:7880 tcp:7880`nUsbFfs tcp:8443 tcp:443"),
        (Response '-s phone1 reverse --remove tcp:8088'),
        (Response '-s phone1 reverse --remove tcp:7880'),
        (Response '-s phone1 reverse --remove tcp:8443'),
        (Response '-s phone2 shell am force-stop com.minduel'),
        (Response '-s phone2 reverse --list' 'UsbFfs tcp:8443 tcp:9999'))
    Assert (-not (Stop-Android 'fake-adb.exe')) 'Device failures should report partial completion.'
    Assert-Consumed
    $Serial = 'phone2'
    Set-Responses @((Response 'devices -l' "phone1 device`nphone2 device"),
        (Response '-s phone2 shell am force-stop com.minduel'), (Response '-s phone2 reverse --list'))
    Assert (Stop-Android 'fake-adb.exe') 'Serial selection or already-absent tunnel failed.'
    Assert-Consumed

    # Exercise the actual orchestration block, with all service/device actions
    # replaced: an Android exception must still reach Docker and report exit 2.
    function Start-Transcript { param($Path) }
    function Stop-Transcript { }
    function Find-Tool { param($Name, $Candidates); return 'fake.exe' }
    function Open-LifecycleLock { param($Path); return (New-Object IO.MemoryStream) }
    function Stop-Android { param($Adb); throw 'Disconnected during cleanup' }
    function Stop-Services { param($Docker); $script:servicesCalled = $true; return $true }
    $SkipAndroid = $false
    $exitCode = 1
    $transcriptStarted = $false
    $lifecycleLock = $null
    $script:servicesCalled = $false
    $main = $ast.EndBlock.Statements | Where-Object { $_ -is [Management.Automation.Language.TryStatementAst] }
    Invoke-Expression $main.Extent.Text
    Assert ($script:servicesCalled -and $exitCode -eq 2) 'Device failure prevented service shutdown or lost partial exit status.'
    Assert (-not $lifecycleLock.CanRead) 'Lifecycle lock was not released.'
} finally {
    # Remove only individually named test files, without recursive deletion.
    foreach ($relative in @('.env.local', 'launcher.lock', 'build/local-admin-web-dev.enabled', 'build/local-launch', 'build')) {
        $path = Join-Path $temporaryRoot $relative
        if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path }
    }
    Remove-Item -LiteralPath $temporaryRoot
}
Write-Host 'PASS: native execution, timeout, retries, lock, Compose profiles, fallback, shutdown verification, device isolation, and tunnel ownership.'
