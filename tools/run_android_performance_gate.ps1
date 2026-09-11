param(
    [string]$Package = 'com.minduel.benchmark',
    [string]$Activity = 'com.minduel.app.PerformanceActivity',
    [string]$DeviceSerial = '',
    [double]$MaximumJankPercent = 10.0,
    [int]$MaximumP95FrameMillis = 33,
    [int]$MaximumColdStartMillis = 2000,
    [int]$MaximumPssKilobytes = 153600
)

$ErrorActionPreference = 'Stop'
$adb = (Get-Command adb -ErrorAction Stop).Source
$deviceArgs = if ($DeviceSerial) { @('-s', $DeviceSerial) } else { @() }
function Invoke-Adb([string[]]$Arguments) { & $adb @deviceArgs @Arguments }
function Require-Metric([string]$Text, [string]$Pattern, [string]$Label) {
    $match = [regex]::Match($Text, $Pattern)
    if (-not $match.Success) { throw "Android performance gate did not report $Label" }
    return $match.Groups[1].Value
}

$component = "$Package/$Activity"
Invoke-Adb @('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP') | Out-Null
Invoke-Adb @('shell', 'wm', 'dismiss-keyguard') | Out-Null
Invoke-Adb @('shell', 'input', 'keyevent', '82') | Out-Null
Start-Sleep -Milliseconds 500
# Sideloaded APKs do not receive the Play Store's install-time profile compilation.
# Install the APK's packaged baseline profile explicitly so this gate measures the
# same optimized code path users receive, then force-stop for a genuine cold launch.
Invoke-Adb @(
    'shell', 'am', 'broadcast',
    '-a', 'androidx.profileinstaller.action.INSTALL_PROFILE',
    '-n', "$Package/androidx.profileinstaller.ProfileInstallReceiver"
) | Out-Null
$profileCompilation = (Invoke-Adb @('shell', 'cmd', 'package', 'compile', '-m', 'speed-profile', '-f', $Package)) -join "`n"
if ($profileCompilation -notmatch '(?m)^Success$') {
    throw "Android performance gate could not compile the packaged baseline profile: $profileCompilation"
}
Invoke-Adb @('shell', 'am', 'force-stop', $Package) | Out-Null
Start-Sleep -Milliseconds 250
$start = Invoke-Adb @('shell', 'am', 'start', '-W', '-S', '-n', $component, '--es', 'com.minduel.app.performance.ROUTE', 'auth')
$startText = $start -join "`n"
$coldStart = [int](Require-Metric $startText '(?:TotalTime|WaitTime):\s+(\d+)' 'cold-start time')
Start-Sleep -Milliseconds 750
Invoke-Adb @('shell', 'dumpsys', 'gfxinfo', $Package, 'reset') | Out-Null
1..4 | ForEach-Object {
    Invoke-Adb @('shell', 'input', 'swipe', '540', '1600', '540', '500', '350') | Out-Null
    Invoke-Adb @('shell', 'input', 'swipe', '540', '500', '540', '1600', '350') | Out-Null
}
$gfx = (Invoke-Adb @('shell', 'dumpsys', 'gfxinfo', $Package)) -join "`n"
$memory = (Invoke-Adb @('shell', 'dumpsys', 'meminfo', $Package)) -join "`n"
$totalFrames = [int](Require-Metric $gfx 'Total frames rendered:\s+(\d+)' 'rendered frames')
if ($totalFrames -le 0) { throw 'Android performance gate rendered no frames; confirm the device is awake and unlocked' }
$jank = [double](Require-Metric $gfx 'Janky frames:\s+\d+\s+\(([\d.]+)%\)' 'jank percentage')
$p95 = [int](Require-Metric $gfx '(?m)^95th percentile:\s+(\d+)ms' 'p95 frame time')
$pss = [int](Require-Metric $memory 'TOTAL PSS:\s+(\d+)' 'TOTAL PSS')
$serial = if ($DeviceSerial) { $DeviceSerial } else { (Invoke-Adb @('get-serialno') | Select-Object -First 1) }
$result = [ordered]@{
    device = $serial
    package = $Package
    coldStartMillis = $coldStart
    scrollJankPercent = $jank
    p95FrameMillis = $p95
    totalPssKilobytes = $pss
    thresholds = [ordered]@{
        maximumColdStartMillis = $MaximumColdStartMillis
        maximumJankPercent = $MaximumJankPercent
        maximumP95FrameMillis = $MaximumP95FrameMillis
        maximumPssKilobytes = $MaximumPssKilobytes
    }
}
$evidence = Join-Path $PSScriptRoot '..\build\evidence\performance\android'
New-Item -ItemType Directory -Force -Path $evidence | Out-Null
$result | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $evidence "$serial-performance-gate.json") -Encoding utf8
$result | Format-List

$failures = @()
if ($coldStart -gt $MaximumColdStartMillis) { $failures += "cold start $coldStart ms" }
if ($jank -gt $MaximumJankPercent) { $failures += "jank $jank%" }
if ($p95 -gt $MaximumP95FrameMillis) { $failures += "p95 frame $p95 ms" }
if ($pss -gt $MaximumPssKilobytes) { $failures += "PSS $pss KiB" }
if ($failures.Count -gt 0) { throw "Android performance gate failed: $($failures -join ', ')" }
