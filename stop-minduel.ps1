<#
.SYNOPSIS
Stops the local Minduel services and Android Studio debug app without deleting data.
.EXAMPLE
.\stop-minduel.ps1
.EXAMPLE
.\stop-minduel.ps1 -SkipAndroid
.EXAMPLE
.\stop-minduel.ps1 -Serial ZY22F2BVM4 -ShutdownAttempts 3
.NOTES
Closes com.minduel on connected, authorized devices (or just -Serial), removes
the USB reverse tunnels owned by the launcher, and stops the minduel-local Docker
project. Missing/offline devices do not prevent service shutdown. Docker Desktop,
other Docker projects, browser windows, and stored data are preserved.
Retries are bounded. Compose failures fall back to project-labelled containers.
Exit 0: complete/already stopped; 1: services could not be verified stopped or
startup lock unavailable; 2: services stopped but device cleanup incomplete.
Logs: build/local-launch. Safe to run repeatedly. Does not require Python.
#>
[CmdletBinding()]
param(
    [string]$Serial,
    [switch]$SkipAndroid,
    [ValidateRange(1, 5)][int]$ShutdownAttempts = 2,
    [ValidateRange(1, 120)][int]$GracePeriodSeconds = 30,
    [ValidateRange(0, 120)][int]$LockWaitSeconds = 30
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$RepositoryRoot = $PSScriptRoot

function Invoke-Native {
    param(
        [string]$FilePath,
        [string[]]$ArgumentList = @(),
        [int]$TimeoutSeconds = 60,
        [string]$WorkingDirectory = $RepositoryRoot
    )
    $quoted = @($ArgumentList | ForEach-Object {
        '"' + [regex]::Replace([regex]::Replace($_, '(\\*)"', '$1$1\"'), '(\\+)$', '$1$1') + '"'
    }) -join ' '
    $info = New-Object System.Diagnostics.ProcessStartInfo
    $info.FileName = $FilePath
    $info.Arguments = $quoted
    if ([IO.Path]::GetExtension($FilePath) -in @('.bat', '.cmd')) {
        $info.FileName = $env:ComSpec
        $info.Arguments = '/d /s /c ""' + $FilePath + '" ' + $quoted + '"'
    }
    $info.WorkingDirectory = $WorkingDirectory
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $info
    $started = $false
    try {
        [void]$process.Start()
        $started = $true
        $stdout = $process.StandardOutput.ReadToEndAsync()
        $stderr = $process.StandardError.ReadToEndAsync()
        $watch = [Diagnostics.Stopwatch]::StartNew()
        $nextUpdate = 20
        while (-not $process.WaitForExit(250)) {
            if ($watch.Elapsed.TotalSeconds -ge $TimeoutSeconds) {
                throw "$([IO.Path]::GetFileName($FilePath)) timed out after $TimeoutSeconds seconds."
            }
            if ($watch.Elapsed.TotalSeconds -ge $nextUpdate) {
                Write-Host "  $([IO.Path]::GetFileName($FilePath)) is still running ($([int]$watch.Elapsed.TotalSeconds)s)..."
                $nextUpdate += 20
            }
        }
        return [pscustomobject]@{
            ExitCode = $process.ExitCode
            Output = ($stdout.GetAwaiter().GetResult() + $stderr.GetAwaiter().GetResult()).Trim()
        }
    } finally {
        if ($started -and -not $process.HasExited) {
            # Terminate only this invocation and its descendants on timeout/cancellation.
            & "$env:SystemRoot\System32\taskkill.exe" /PID $process.Id /T /F | Out-Null
        }
        $process.Dispose()
    }
}

function Invoke-Retry {
    param([string]$FilePath, [string[]]$ArgumentList, [int]$TimeoutSeconds = 30)
    for ($attempt = 1; $attempt -le $ShutdownAttempts; $attempt++) {
        try {
            $result = Invoke-Native -FilePath $FilePath -ArgumentList $ArgumentList -TimeoutSeconds $TimeoutSeconds
            if ($result.ExitCode -eq 0) { return $result }
            $failure = "exit $($result.ExitCode): $($result.Output)"
        } catch { $failure = $_.Exception.Message }
        if ($attempt -lt $ShutdownAttempts) {
            Write-Warning "Command failed ($failure). Retrying..."
            Start-Sleep -Seconds 2
        }
    }
    throw "$([IO.Path]::GetFileName($FilePath)) $($ArgumentList[0]) failed: $failure"
}

function Find-Tool {
    param([string]$Name, [string[]]$Candidates)
    $command = Get-Command $Name -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($command) { return $command.Source }
    foreach ($candidate in $Candidates) {
        if ($candidate -and (Test-Path -LiteralPath $candidate -PathType Leaf)) { return $candidate }
    }
    return $null
}

function Stop-Android {
    param([string]$Adb)
    if (-not $Adb) { Write-Warning 'ADB not found; device cleanup skipped.'; return $false }
    $result = Invoke-Retry $Adb @('devices', '-l')
    $devices = @($result.Output -split '\r?\n' | ForEach-Object {
        if ($_ -match '^(\S+)\s+(device|offline|unauthorized)\b') {
            [pscustomobject]@{ Serial = $Matches[1]; State = $Matches[2] }
        }
    })
    if ($Serial) { $devices = @($devices | Where-Object Serial -EQ $Serial) }
    if (-not $devices.Count) {
        if ($Serial) { Write-Warning "Device $Serial is not connected."; return $false }
        Write-Host 'No connected Android device; nothing to close.'
        return $true
    }
    $complete = $true
    foreach ($device in $devices) {
        if ($device.State -ne 'device') {
            Write-Warning "Device $($device.Serial) is $($device.State); skipping device cleanup."
            $complete = $false
            continue
        }
        try {
            Write-Host "Closing Minduel on $($device.Serial)..."
            $null = Invoke-Retry $Adb @('-s', $device.Serial, 'shell', 'am', 'force-stop', 'com.minduel')
        } catch { Write-Warning $_.Exception.Message; $complete = $false }
        # Still try the tunnel even if closing the app failed. Never remove an
        # unrelated mapping or all mappings from a developer's device.
        try {
            $tunnels = Invoke-Retry $Adb @('-s', $device.Serial, 'reverse', '--list')
            foreach ($tunnel in @(
                @{ Device = 'tcp:8088'; Host = 'tcp:8088' },
                @{ Device = 'tcp:7880'; Host = 'tcp:7880' },
                @{ Device = 'tcp:8443'; Host = 'tcp:443' }
            )) {
                $pattern = '(?m)^\S+\s+' + [regex]::Escape($tunnel.Device) + '\s+' + [regex]::Escape($tunnel.Host) + '\s*$'
                if ($tunnels.Output -match $pattern) {
                    $null = Invoke-Retry $Adb @('-s', $device.Serial, 'reverse', '--remove', $tunnel.Device)
                }
            }
        } catch { Write-Warning $_.Exception.Message; $complete = $false }
    }
    return $complete
}

function Get-ProjectContainers {
    param([string]$Docker, [switch]$RunningOnly)
    $arguments = @('ps')
    if (-not $RunningOnly) { $arguments += '--all' }
    $arguments += @('--filter', 'label=com.docker.compose.project=minduel-local', '--format', '{{.ID}}')
    $result = Invoke-Retry $Docker $arguments
    foreach ($line in ($result.Output -split '\r?\n')) {
        if (-not $line.Trim()) { continue }
        if ($line.Trim() -notmatch '^[a-f0-9]{12,64}$') {
            throw "Unexpected Docker container inventory: $line"
        }
        $line.Trim()
    }
}

function Get-ComposeStopArguments {
    $envPath = Join-Path $RepositoryRoot '.env.local'
    if (-not (Test-Path -LiteralPath $envPath)) { throw '.env.local missing; using container fallback.' }
    $profile = $null
    foreach ($line in (Get-Content -LiteralPath $envPath)) {
        if ($line -match '^\s*MINDUEL_NETWORK_PROFILE\s*=\s*["'']?(lan|emulator)["'']?\s*(?:#.*)?$') { $profile = $Matches[1] }
    }
    if (-not $profile) { throw 'No valid local network profile; using container fallback.' }
    $arguments = @('compose', '-p', 'minduel-local', '--env-file', $envPath,
        '-f', (Join-Path $RepositoryRoot 'infrastructure/compose/compose.yaml'),
        '-f', (Join-Path $RepositoryRoot "infrastructure/compose/compose.$profile.yaml"))
    if (Test-Path -LiteralPath (Join-Path $RepositoryRoot 'build/local-admin-web-dev.enabled')) {
        $arguments += @('-f', (Join-Path $RepositoryRoot 'infrastructure/compose/compose.admin-dev.yaml'))
    }
    return $arguments + @('--profile', $profile, 'down', '--timeout', "$GracePeriodSeconds", '--remove-orphans')
}

function Stop-Services {
    param([string]$Docker)
    if (-not $Docker) { throw 'Docker executable not found; cannot verify services are stopped.' }
    $containers = @(Get-ProjectContainers $Docker)
    if (-not $containers.Count) { Write-Host 'Minduel services are already stopped.'; return $true }
    try {
        Write-Host 'Stopping the minduel-local Compose stack...'
        $arguments = @(Get-ComposeStopArguments)
        $result = Invoke-Retry $Docker $arguments -TimeoutSeconds ([Math]::Max(120, ($GracePeriodSeconds + 10) * $containers.Count))
        if ($result.Output) { Write-Host $result.Output }
    } catch { Write-Warning "Compose shutdown did not complete: $($_.Exception.Message)" }

    # Re-inventory even after a successful Compose exit. Missing configuration,
    # partial shutdowns, and old/orphaned containers must not hide running work.
    foreach ($container in @(Get-ProjectContainers $Docker -RunningOnly)) {
        try {
            Write-Host "Stopping remaining Minduel container $container..."
            # Docker cannot stop a paused container until it is unpaused.
            $state = Invoke-Retry $Docker @('inspect', '--format', '{{.State.Paused}}', $container)
            if ($state.Output -eq 'true') { $null = Invoke-Retry $Docker @('unpause', $container) }
            $null = Invoke-Retry $Docker @('stop', '--time', "$GracePeriodSeconds", $container) -TimeoutSeconds ($GracePeriodSeconds + 30)
        } catch { Write-Warning "Container $container shutdown failed: $($_.Exception.Message)" }
    }
    $remaining = @(Get-ProjectContainers $Docker -RunningOnly)
    if ($remaining.Count) {
        Write-Warning "Minduel containers still running: $($remaining -join ', ')"
        return $false
    }
    Write-Host 'Verified: all Minduel services are stopped. Stored data is preserved.'
    return $true
}

function Open-LifecycleLock {
    param([string]$Path)
    $watch = [Diagnostics.Stopwatch]::StartNew()
    do {
        try { return [IO.File]::Open($Path, 'OpenOrCreate', 'ReadWrite', 'None') }
        catch [IO.IOException] {
            if ($watch.Elapsed.TotalSeconds -ge $LockWaitSeconds) {
                throw 'Minduel startup or shutdown is still running. Try again when it finishes.'
            }
            Start-Sleep -Milliseconds 250
        }
    } while ($true)
}

$exitCode = 1
$lifecycleLock = $null
$transcriptStarted = $false
try {
    $logDirectory = Join-Path $RepositoryRoot 'build/local-launch'
    $null = New-Item -ItemType Directory -Path $logDirectory -Force
    try {
        $logPath = Join-Path $logDirectory ("stop-{0}-{1}.log" -f (Get-Date -Format 'yyyyMMdd-HHmmss'), $PID)
        $null = Start-Transcript -Path $logPath
        $transcriptStarted = $true
    } catch { Write-Warning "Could not start shutdown log: $($_.Exception.Message)" }
    $lifecycleLock = Open-LifecycleLock (Join-Path $logDirectory 'launcher.lock')

    $androidComplete = $true
    if (-not $SkipAndroid) {
        try {
            $adbCandidates = @()
            foreach ($sdk in @($env:ANDROID_SDK_ROOT, $env:ANDROID_HOME, "$env:LOCALAPPDATA\Android\Sdk")) {
                if ($sdk) { $adbCandidates += Join-Path $sdk 'platform-tools/adb.exe' }
            }
            $androidComplete = Stop-Android (Find-Tool 'adb.exe' $adbCandidates)
        } catch { Write-Warning "Android cleanup failed: $($_.Exception.Message)"; $androidComplete = $false }
    }
    # Android errors never prevent shutdown of the backend and its services.
    $docker = Find-Tool 'docker.exe' @("$env:ProgramFiles\Docker\Docker\resources\bin\docker.exe")
    if (Stop-Services $docker) {
        $exitCode = 0
        if (-not $androidComplete) {
            $exitCode = 2
            Write-Warning 'Services are stopped, but Android cleanup is incomplete (exit 2).'
        }
    }
} catch { Write-Warning "Shutdown incomplete: $($_.Exception.Message)" }
finally {
    if ($lifecycleLock) { $lifecycleLock.Dispose() }
    if ($transcriptStarted) { try { Stop-Transcript | Out-Null } catch { Write-Warning $_.Exception.Message } }
}
exit $exitCode
