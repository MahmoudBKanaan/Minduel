[CmdletBinding()]
param(
    [string]$Serial,
    [switch]$Clean,
    [switch]$NoLaunch,
    [switch]$PreserveAppData,
    [ValidateRange(1, 3)]
    [int]$Attempts = 2
)

<#
.SYNOPSIS
Builds the latest debuggable Minduel APK, installs it on a USB-authorized
Android phone, and launches it unless -NoLaunch is supplied. If Android reports
that an existing installation has an incompatible signature, the script removes
that installation and retries. Use -PreserveAppData to disable that fallback.

.EXAMPLE
./build-and-install-debug-apk.ps1

.EXAMPLE
./build-and-install-debug-apk.ps1 -Serial ZY22F2BVM4 -Clean
#>

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$RepositoryRoot = $PSScriptRoot
$Installer = Join-Path $RepositoryRoot 'install-android-debug.ps1'
$MetadataPath = Join-Path $RepositoryRoot `
    'android\app\build\outputs\apk\productionStandardLayout\debug\output-metadata.json'

if (-not (Test-Path -LiteralPath $Installer)) {
    throw "The canonical Android build/install script is missing: $Installer"
}

function Get-AdbPath {
    $command = Get-Command adb -ErrorAction SilentlyContinue
    if ($command) { return $command.Source }
    foreach ($sdk in @($env:ANDROID_SDK_ROOT, $env:ANDROID_HOME, (Join-Path $env:LOCALAPPDATA 'Android\Sdk')) |
        Where-Object { $_ }) {
        $candidate = Join-Path $sdk 'platform-tools\adb.exe'
        if (Test-Path -LiteralPath $candidate) { return $candidate }
    }
    throw 'adb was not found. Install Android SDK Platform-Tools or add adb to PATH.'
}

function Get-SelectedDevice {
    param([string]$AdbPath)
    $lines = @(& $AdbPath devices -l)
    $unauthorized = @($lines | Select-Object -Skip 1 |
        Where-Object { $_ -match '^\S+\s+unauthorized(?:\s|$)' })
    if ($unauthorized.Count -gt 0) {
        throw 'A connected device is unauthorized. Unlock it and accept the USB debugging prompt.'
    }
    $devices = @($lines | Select-Object -Skip 1 |
        Where-Object { $_ -match '^\S+\s+device(?:\s|$)' } |
        ForEach-Object { ($_ -split '\s+')[0] })
    if ($Serial) {
        if ($Serial -notin $devices) { throw "Device '$Serial' is not connected and authorized." }
        return $Serial
    }
    if ($devices.Count -eq 1) { return $devices[0] }
    if ($devices.Count -eq 0) { throw 'No authorized Android phone is connected.' }
    throw "Multiple devices are connected. Rerun with -Serial <serial>. Found: $($devices -join ', ')"
}

function Invoke-CanonicalInstaller {
    param([string[]]$Arguments)

    $lines = [System.Collections.Generic.List[string]]::new()
    $previousPreference = $ErrorActionPreference
    try {
        # The child installer can relay harmless Gradle/helper warnings on
        # stderr. Under Windows PowerShell 5.1 those become error records, so
        # keep collecting output and use the child process exit code.
        $ErrorActionPreference = 'Continue'
        & powershell.exe @Arguments 2>&1 | ForEach-Object {
            $text = $_.ToString()
            $lines.Add($text)
            Write-Host $text
        }
        $installerExitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousPreference
    }
    return [pscustomobject]@{
        ExitCode = $installerExitCode
        Text = $lines -join [Environment]::NewLine
    }
}

$adb = Get-AdbPath
& $adb start-server | Out-Null
$selectedDevice = Get-SelectedDevice -AdbPath $adb

$succeeded = $false
for ($attempt = 1; $attempt -le $Attempts; $attempt++) {
    Write-Host "Building and installing the Minduel debug APK (attempt $attempt/$Attempts)..." -ForegroundColor Cyan
    $arguments = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $Installer, '-Serial', $selectedDevice)
    if ($Clean -and $attempt -eq 1) { $arguments += '-Clean' }
    if ($NoLaunch) { $arguments += '-NoLaunch' }

    $result = Invoke-CanonicalInstaller -Arguments $arguments
    if ($result.ExitCode -eq 0) {
        $succeeded = $true
        break
    }

    if ($result.Text -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE') {
        if ($PreserveAppData) {
            throw 'The installed com.minduel uses a different signing key. Remove -PreserveAppData to permit uninstalling it and clearing its local data.'
        }
        Write-Warning 'The installed com.minduel uses a different signing key. Uninstalling it (including local app data) before retrying.'
        & $adb -s $selectedDevice uninstall 'com.minduel'
        if ($LASTEXITCODE -ne 0) { throw 'Could not uninstall the incompatible com.minduel package.' }

        $retryArguments = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $Installer, '-Serial', $selectedDevice)
        if ($NoLaunch) { $retryArguments += '-NoLaunch' }
        $result = Invoke-CanonicalInstaller -Arguments $retryArguments
        if ($result.ExitCode -eq 0) {
            $succeeded = $true
            break
        }
    }
    if ($attempt -lt $Attempts) {
        Write-Warning "Build/install failed; retrying in $($attempt * 3) seconds."
        Start-Sleep -Seconds ($attempt * 3)
    }
}
if (-not $succeeded) {
    throw "The Minduel debug APK could not be built and installed after $Attempts attempt(s)."
}

if (-not (Test-Path -LiteralPath $MetadataPath)) {
    throw "Build succeeded but APK metadata is missing: $MetadataPath"
}
$metadata = Get-Content -LiteralPath $MetadataPath -Raw | ConvertFrom-Json
if ($metadata.variantName -ne 'productionStandardLayoutDebug' -or $metadata.elements.Count -ne 1) {
    throw 'Unexpected APK metadata; expected one productionStandardLayoutDebug artifact.'
}
$apk = Join-Path (Split-Path -Parent $MetadataPath) ([string]$metadata.elements[0].outputFile)
if (-not (Test-Path -LiteralPath $apk)) { throw "Generated APK is missing: $apk" }

$applicationId = [string]$metadata.applicationId
$installedPath = (& $adb -s $selectedDevice shell pm path $applicationId | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $installedPath -notmatch '(?m)^package:') {
    throw "Android did not report $applicationId as installed on $selectedDevice."
}

Write-Host 'Minduel debug APK built and installed successfully.' -ForegroundColor Green
Write-Host "Device:  $selectedDevice"
Write-Host "Package: $applicationId"
Write-Host "APK:     $apk"
