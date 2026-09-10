[CmdletBinding()]
param(
    [string]$Serial,
    [ValidateSet(
        'com.minduel.lan',
        'com.minduel.review',
        'com.minduel',
        'com.minduel.academic',
        'com.minduel.academic.lan',
        'com.minduel.academic.review'
    )]
    [string]$PackageName,
    [ValidateRange(1, 5)]
    [int]$Attempts = 2
)

<#
.SYNOPSIS
Clears all local Minduel app data on one USB-authorized Android device and
restarts the app.

.DESCRIPTION
This removes the selected package's accounts, preferences, databases, cache,
and granted runtime permissions from the phone. It does not uninstall the APK,
delete backend data, or reset Docker services.

.EXAMPLE
./reset-minduel-phone.ps1

.EXAMPLE
./reset-minduel-phone.ps1 -Serial ZY22F2BVM4 -PackageName com.minduel.lan
#>

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function Find-Adb {
    $command = Get-Command adb -ErrorAction SilentlyContinue
    if ($command) { return $command.Source }

    $sdkCandidates = @(
        $env:ANDROID_SDK_ROOT,
        $env:ANDROID_HOME,
        (Join-Path $env:LOCALAPPDATA 'Android\Sdk')
    ) | Where-Object { $_ }
    foreach ($sdk in $sdkCandidates) {
        $candidate = Join-Path $sdk 'platform-tools\adb.exe'
        if (Test-Path -LiteralPath $candidate) { return $candidate }
    }
    throw 'adb was not found. Install Android SDK Platform-Tools or add adb to PATH.'
}

function Invoke-Adb {
    param(
        [Parameter(Mandatory)][string[]]$ArgumentList,
        [Parameter(Mandatory)][string]$Description,
        [int]$RetryCount = 1,
        [switch]$CaptureOutput
    )

    for ($attempt = 1; $attempt -le $RetryCount; $attempt++) {
        if ($CaptureOutput) {
            $output = (& $script:Adb @ArgumentList 2>&1 | Out-String).Trim()
        } else {
            & $script:Adb @ArgumentList
            $output = $null
        }
        $exitCode = $LASTEXITCODE
        if ($exitCode -eq 0) { return $output }
        if ($attempt -lt $RetryCount) {
            Write-Warning "$Description failed with exit code $exitCode; retrying."
            Start-Sleep -Seconds ([Math]::Min(5, $attempt * 2))
        }
    }
    throw "$Description failed after $RetryCount attempt(s)."
}

try {
    $script:Adb = Find-Adb
    & $script:Adb start-server | Out-Null

    $deviceLines = @(& $script:Adb devices -l)
    $unauthorized = @($deviceLines | Select-Object -Skip 1 |
        Where-Object { $_ -match '^\S+\s+unauthorized(?:\s|$)' })
    if ($unauthorized.Count -gt 0) {
        throw 'A connected device is unauthorized. Unlock it and accept the USB debugging prompt.'
    }

    $devices = @($deviceLines | Select-Object -Skip 1 |
        Where-Object { $_ -match '^\S+\s+device(?:\s|$)' } |
        ForEach-Object { ($_ -split '\s+')[0] })
    if ($Serial) {
        if ($Serial -notin $devices) {
            throw "Device '$Serial' is not connected and authorized. Connected devices: $($devices -join ', ')"
        }
        $selectedDevice = $Serial
    } elseif ($devices.Count -eq 1) {
        $selectedDevice = $devices[0]
    } elseif ($devices.Count -eq 0) {
        throw 'No authorized Android device is connected through USB debugging.'
    } else {
        throw "Multiple devices are connected. Rerun with -Serial <serial>. Found: $($devices -join ', ')"
    }

    $installedOutput = Invoke-Adb -ArgumentList @(
        '-s', $selectedDevice, 'shell', 'pm', 'list', 'packages', 'com.minduel'
    ) -Description 'List installed Minduel packages' -CaptureOutput
    $installedPackages = @($installedOutput -split "`r?`n" |
        Where-Object { $_ -match '^package:com\.minduel(?:\.|$)' } |
        ForEach-Object { $_.Substring('package:'.Length).Trim() })

    if ($PackageName) {
        if ($PackageName -notin $installedPackages) {
            throw "Package '$PackageName' is not installed on device $selectedDevice. Installed Minduel packages: $($installedPackages -join ', ')"
        }
        $selectedPackage = $PackageName
    } else {
        $priority = @(
            'com.minduel.lan',
            'com.minduel.review',
            'com.minduel',
            'com.minduel.academic.lan',
            'com.minduel.academic.review',
            'com.minduel.academic'
        )
        $selectedPackage = $priority | Where-Object { $_ -in $installedPackages } | Select-Object -First 1
        if (-not $selectedPackage) {
            throw "No supported Minduel package is installed on device $selectedDevice."
        }
        if ($installedPackages.Count -gt 1) {
            Write-Host "Multiple Minduel packages found; selected '$selectedPackage'. Use -PackageName to choose another."
        }
    }

    Write-Host "Stopping $selectedPackage on device $selectedDevice..."
    Invoke-Adb -ArgumentList @('-s', $selectedDevice, 'shell', 'am', 'force-stop', $selectedPackage) `
        -Description 'Stop Minduel' -RetryCount $Attempts

    Write-Host "Deleting all local app data for $selectedPackage..." -ForegroundColor Yellow
    $clearResult = Invoke-Adb -ArgumentList @(
        '-s', $selectedDevice, 'shell', 'pm', 'clear', $selectedPackage
    ) -Description 'Clear Minduel application data' -RetryCount $Attempts -CaptureOutput
    if ($clearResult -notmatch '(?m)^Success\s*$') {
        throw "Android did not confirm that app data was cleared. Response: $clearResult"
    }

    $installedPath = Invoke-Adb -ArgumentList @(
        '-s', $selectedDevice, 'shell', 'pm', 'path', $selectedPackage
    ) -Description 'Verify Minduel remains installed' -CaptureOutput
    if ($installedPath -notmatch '(?m)^package:') {
        throw "Package '$selectedPackage' is no longer available after clearing its data."
    }

    Write-Host "Restarting $selectedPackage..."
    $launchResult = Invoke-Adb -ArgumentList @(
        '-s', $selectedDevice, 'shell', 'monkey', '-p', $selectedPackage,
        '-c', 'android.intent.category.LAUNCHER', '1'
    ) -Description 'Restart Minduel' -RetryCount $Attempts -CaptureOutput
    if ($launchResult -notmatch 'Events injected:\s*1') {
        throw "Android did not confirm the launcher event. Response: $launchResult"
    }

    Start-Sleep -Milliseconds 750
    $foreground = Invoke-Adb -ArgumentList @(
        '-s', $selectedDevice, 'shell', 'dumpsys', 'activity', 'activities'
    ) -Description 'Verify the restarted app' -CaptureOutput
    if ($foreground -notmatch [regex]::Escape($selectedPackage)) {
        Write-Warning 'Minduel was launched, but Android did not report it in the current activity state.'
    }

    Write-Host "Minduel data was cleared and $selectedPackage was restarted on $selectedDevice." -ForegroundColor Green
} catch {
    Write-Error $_
    exit 1
}
