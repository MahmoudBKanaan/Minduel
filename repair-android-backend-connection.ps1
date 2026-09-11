[CmdletBinding()]
param(
    [string]$Serial,
    [ValidateRange(1, 10)]
    [int]$Attempts = 3,
    [ValidateRange(0, 120)]
    [int]$DeviceWaitSeconds = 15,
    [ValidateRange(5, 120)]
    [int]$ApiTimeoutSeconds = 15
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

function Find-Adb {
    $command = Get-Command adb -ErrorAction SilentlyContinue
    if ($command) {
        return $command.Source
    }

    $sdkCandidates = @(
        $env:ANDROID_SDK_ROOT,
        $env:ANDROID_HOME,
        (Join-Path $env:LOCALAPPDATA "Android\Sdk")
    ) | Where-Object { $_ }

    foreach ($sdk in $sdkCandidates) {
        $candidate = Join-Path $sdk "platform-tools\adb.exe"
        if (Test-Path -LiteralPath $candidate) {
            return $candidate
        }
    }

    throw "adb was not found. Install Android SDK Platform-Tools or add adb to PATH."
}

function Invoke-Adb {
    param(
        [Parameter(Mandatory)]
        [string[]]$Arguments,
        [Parameter(Mandatory)]
        [string]$Description,
        [int]$RetryCount = $Attempts
    )

    $lastOutput = ""
    for ($attempt = 1; $attempt -le $RetryCount; $attempt++) {
        $previousPreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = "Continue"
            $lastOutput = (& $script:AdbPath @Arguments 2>&1 | Out-String).Trim()
            $exitCode = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = $previousPreference
        }

        if ($exitCode -eq 0) {
            return $lastOutput
        }

        if ($attempt -lt $RetryCount) {
            Write-Warning "$Description failed (attempt $attempt/$RetryCount). Retrying..."
            Start-Sleep -Seconds ([Math]::Min($attempt * 2, 5))
        }
    }

    $detail = if ($lastOutput) { " Output: $lastOutput" } else { "" }
    throw "$Description failed after $RetryCount attempt(s).$detail"
}

function Get-ConnectedDevices {
    $output = Invoke-Adb -Arguments @("devices", "-l") -Description "List Android devices"
    $lines = @($output -split "`r?`n" | Select-Object -Skip 1)

    $unauthorized = @(
        $lines |
            Where-Object { $_ -match '^\S+\s+unauthorized(?:\s|$)' } |
            ForEach-Object { ($_ -split '\s+')[0] }
    )
    if ($unauthorized.Count -gt 0) {
        Write-Warning "Unauthorized device(s): $($unauthorized -join ', '). Unlock each device and accept the USB debugging prompt."
    }

    return @(
        $lines |
            Where-Object { $_ -match '^\S+\s+device(?:\s|$)' } |
            ForEach-Object { ($_ -split '\s+')[0] }
    )
}

function Select-Device {
    $stopwatch = [Diagnostics.Stopwatch]::StartNew()
    do {
        $devices = @(Get-ConnectedDevices)
        if ($Serial) {
            if ($Serial -in $devices) {
                return $Serial
            }
        } elseif ($devices.Count -eq 1) {
            return $devices[0]
        } elseif ($devices.Count -gt 1) {
            throw "Multiple Android devices are connected. Run again with -Serial <device-serial>. Found: $($devices -join ', ')"
        }

        if ($stopwatch.Elapsed.TotalSeconds -lt $DeviceWaitSeconds) {
            Write-Host "Waiting for an authorized Android device..."
            Start-Sleep -Seconds ([Math]::Min(3, [Math]::Max(1, $DeviceWaitSeconds)))
        }
    } while ($stopwatch.Elapsed.TotalSeconds -lt $DeviceWaitSeconds)

    if ($Serial) {
        throw "Device '$Serial' is not connected and authorized. Check the USB cable and USB debugging authorization."
    }
    throw "No authorized Android device is connected. Check the USB cable and accept the USB debugging prompt."
}

function Test-ApiHealth {
    $lastFailure = ""
    for ($attempt = 1; $attempt -le $Attempts; $attempt++) {
        try {
            $healthArguments = @{
                UseBasicParsing = $true
                Uri = "http://127.0.0.1:8088/v1/status?clientProtocolVersion=1"
                TimeoutSec = $ApiTimeoutSeconds
            }
            $response = Invoke-WebRequest @healthArguments
            if ($response.StatusCode -eq 200) {
                return $true
            }
            $lastFailure = "HTTP $($response.StatusCode)"
        } catch {
            $lastFailure = $_.Exception.Message
        }

        if ($attempt -lt $Attempts) {
            Write-Warning "Minduel API health check failed (attempt $attempt/$Attempts): $lastFailure. Retrying..."
            Start-Sleep -Seconds ([Math]::Min($attempt * 2, 5))
        }
    }

    Write-Warning "The USB tunnels are configured, but the Minduel API is unavailable on PC port 8088 after $Attempts attempt(s): $lastFailure"
    return $false
}

$script:AdbPath = Find-Adb
Write-Host "Using adb: $script:AdbPath"

Invoke-Adb -Arguments @("start-server") -Description "Start the Android debugging bridge" | Out-Null
$selectedDevice = Select-Device
Write-Host "Repairing Minduel USB tunnels for device $selectedDevice..."

$requiredTunnels = @(
    @{ Device = "tcp:8088"; Host = "tcp:8088"; Purpose = "API and WebSocket" },
    @{ Device = "tcp:7880"; Host = "tcp:7880"; Purpose = "LiveKit signaling" },
    @{ Device = "tcp:8443"; Host = "tcp:443"; Purpose = "local TLS" }
)

foreach ($tunnel in $requiredTunnels) {
    $tunnelArguments = @{
        Arguments = @("-s", $selectedDevice, "reverse", $tunnel.Device, $tunnel.Host)
        Description = "Configure the $($tunnel.Purpose) tunnel $($tunnel.Device) -> $($tunnel.Host)"
    }
    Invoke-Adb @tunnelArguments | Out-Null
}

$reverseList = Invoke-Adb `
    -Arguments @("-s", $selectedDevice, "reverse", "--list") `
    -Description "Verify Android reverse tunnels"

$missing = @()
foreach ($tunnel in $requiredTunnels) {
    $pattern = '(?m)^\S+\s+' + [regex]::Escape($tunnel.Device) + '\s+' + [regex]::Escape($tunnel.Host) + '\s*$'
    if ($reverseList -notmatch $pattern) {
        $missing += "$($tunnel.Device) -> $($tunnel.Host)"
    }
}

if ($missing.Count -gt 0) {
    throw "ADB reported success, but these tunnels are missing: $($missing -join ', ')"
}

if (-not (Test-ApiHealth)) {
    throw "ADB tunnel repair succeeded, but the local backend is not ready. Ensure Docker Desktop is running and start the Minduel stack with .\start-minduel.ps1."
}

Write-Host "Minduel Android backend connection repaired successfully." -ForegroundColor Green
Write-Host "The app will normally reconnect automatically; use Android Studio Run if it is not currently open."
