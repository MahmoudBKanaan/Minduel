[CmdletBinding()]
param(
    [string]$Serial,
    [switch]$Clean,
    [switch]$NoLaunch
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

$repoRoot = $PSScriptRoot
$androidRoot = Join-Path $repoRoot "android"
$gradleWrapper = Join-Path $androidRoot "gradlew.bat"
$variant = "productionStandardLayoutDebug"
$assembleTask = ":app:assembleProductionStandardLayoutDebug"

if (-not (Test-Path -LiteralPath $gradleWrapper)) {
    throw "Android Gradle wrapper not found at $gradleWrapper"
}

function Find-Jdk25 {
    $candidates = [System.Collections.Generic.List[string]]::new()
    if ($env:JAVA_HOME) {
        $candidates.Add($env:JAVA_HOME)
    }
    $candidates.Add((Join-Path $env:USERPROFILE ".jdks\temurin-25"))
    $jdksRoot = Join-Path $env:USERPROFILE ".jdks"
    if (Test-Path -LiteralPath $jdksRoot) {
        Get-ChildItem -LiteralPath $jdksRoot -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -match "25" } |
            ForEach-Object { $candidates.Add($_.FullName) }
    }

    foreach ($candidate in $candidates | Select-Object -Unique) {
        $java = Join-Path $candidate "bin\java.exe"
        if (-not (Test-Path -LiteralPath $java)) {
            continue
        }
        $previousPreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = "Continue"
            $versionText = (& $java -version 2>&1 | Out-String)
        } finally {
            $ErrorActionPreference = $previousPreference
        }
        if ($versionText -match 'version "25(?:\.|\")') {
            return $candidate
        }
    }
    throw "JDK 25 was not found. Install JDK 25 or set JAVA_HOME to a JDK 25 installation."
}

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

$javaHome = Find-Jdk25
$adb = Find-Adb
$platformTools = Split-Path -Parent $adb
$sdkRoot = Split-Path -Parent $platformTools
$env:JAVA_HOME = $javaHome
$env:ANDROID_HOME = $sdkRoot
$env:ANDROID_SDK_ROOT = $sdkRoot
$env:Path = "$(Join-Path $javaHome 'bin');$platformTools;$env:Path"

$deviceLines = @(& $adb devices -l)
$authorizedDevices = @(
    $deviceLines |
        Select-Object -Skip 1 |
        Where-Object { $_ -match '^\S+\s+device(?:\s|$)' } |
        ForEach-Object { ($_ -split '\s+')[0] }
)
$unauthorizedDevices = @(
    $deviceLines |
        Select-Object -Skip 1 |
        Where-Object { $_ -match '^\S+\s+unauthorized(?:\s|$)' }
)

if ($unauthorizedDevices.Count -gt 0) {
    throw "An unauthorized Android device is connected. Unlock it and accept the USB debugging prompt."
}
if ($Serial) {
    if ($Serial -notin $authorizedDevices) {
        throw "Device '$Serial' is not connected and authorized. Connected devices: $($authorizedDevices -join ', ')"
    }
    $selectedDevice = $Serial
} elseif ($authorizedDevices.Count -eq 1) {
    $selectedDevice = $authorizedDevices[0]
} elseif ($authorizedDevices.Count -eq 0) {
    throw "No authorized Android device is connected."
} else {
    throw "Multiple devices are connected. Run again with -Serial <device-serial>."
}

$deviceApiText = (& $adb -s $selectedDevice shell getprop ro.build.version.sdk | Out-String).Trim()
$deviceApi = 0
if (-not [int]::TryParse($deviceApiText, [ref]$deviceApi)) {
    throw "Could not determine Android API level for device $selectedDevice."
}

Write-Host "Building $variant with JDK 25 for device $selectedDevice (API $deviceApi)..."
$gradleArguments = @("--no-daemon")
if ($Clean) {
    $gradleArguments += "clean"
}
$gradleArguments += $assembleTask

Push-Location $androidRoot
try {
    # Gradle and finalized helper tasks can write warnings to stderr even when
    # Gradle exits successfully. Windows PowerShell 5.1 turns native stderr into
    # a terminating NativeCommandError under Stop, so judge the build by its
    # process exit code instead.
    $previousPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = "Continue"
        & $gradleWrapper @gradleArguments
        $gradleExitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousPreference
    }
    if ($gradleExitCode -ne 0) {
        throw "Gradle build failed with exit code $gradleExitCode."
    }
} finally {
    Pop-Location
}

$outputDirectory = Join-Path $androidRoot "app\build\outputs\apk\productionStandardLayout\debug"
$metadataPath = Join-Path $outputDirectory "output-metadata.json"
if (-not (Test-Path -LiteralPath $metadataPath)) {
    throw "APK output metadata was not generated at $metadataPath"
}
$metadata = Get-Content -LiteralPath $metadataPath -Raw | ConvertFrom-Json
if ($metadata.variantName -ne $variant -or $metadata.elements.Count -ne 1) {
    throw "Unexpected APK metadata; expected exactly one $variant artifact."
}
$applicationId = [string]$metadata.applicationId
$apk = Join-Path $outputDirectory ([string]$metadata.elements[0].outputFile)
if (-not (Test-Path -LiteralPath $apk)) {
    throw "Built APK not found at $apk"
}

$buildToolsRoot = Join-Path $sdkRoot "build-tools"
$buildTools = Get-ChildItem -LiteralPath $buildToolsRoot -Directory |
    Where-Object { $_.Name -match '^\d+\.\d+\.\d+' } |
    Sort-Object { [version]($_.Name -replace '-.*$', '') } -Descending |
    Select-Object -First 1
if (-not $buildTools) {
    throw "Android SDK Build-Tools were not found under $buildToolsRoot"
}
$aapt = Join-Path $buildTools.FullName "aapt.exe"
$apkSigner = Join-Path $buildTools.FullName "apksigner.bat"
$badging = (& $aapt dump badging $apk | Out-String)
if ($badging -notmatch '(?m)^application-debuggable\s*$') {
    throw "Refusing to install: the generated APK is not marked debuggable."
}
$previousPreference = $ErrorActionPreference
try {
    $ErrorActionPreference = "Continue"
    $signature = (& $apkSigner verify --verbose --print-certs $apk 2>&1 | Out-String)
} finally {
    $ErrorActionPreference = $previousPreference
}
if ($LASTEXITCODE -ne 0 -or $signature -notmatch 'CN=Android Debug') {
    throw "Refusing to install: APK signature verification or debug-certificate verification failed."
}

Write-Host "Installing debuggable APK: $apk"
& $adb -s $selectedDevice install -r -t -d $apk
if ($LASTEXITCODE -ne 0) {
    throw "adb install failed with exit code $LASTEXITCODE."
}
$installedPath = (& $adb -s $selectedDevice shell pm path $applicationId | Out-String).Trim()
if ($installedPath -notmatch '^package:') {
    throw "Package $applicationId was not found on device after installation."
}

& $adb -s $selectedDevice reverse tcp:8088 tcp:8088
if ($LASTEXITCODE -ne 0) {
    throw "Could not configure the debug API USB tunnel on port 8088."
}

if (-not $NoLaunch) {
    & $adb -s $selectedDevice shell monkey -p $applicationId -c android.intent.category.LAUNCHER 1 | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Package installed, but launching $applicationId failed."
    }
}

Write-Host "Installed $applicationId on $selectedDevice from $apk"
Write-Host "Debug API: http://127.0.0.1:8088/ through USB forwarding. Start the local Minduel stack to serve this endpoint."
if ($deviceApi -ge 30) {
    Write-Host "Live Edit device requirement is satisfied (API $deviceApi). Use Android Studio's Run action with Live Edit set to Automatic."
} else {
    Write-Warning "Live Edit requires Android API 30 or newer; this device reports API $deviceApi."
}
