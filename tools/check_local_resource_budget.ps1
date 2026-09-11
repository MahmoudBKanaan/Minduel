param(
    [ValidateSet('lean', 'media', 'full')]
    [string]$StackMode = 'lean',
    [ValidateRange(1, 12)]
    [int]$Samples = 3,
    [ValidateRange(1, 30)]
    [int]$IntervalSeconds = 5
)

$ErrorActionPreference = 'Stop'
$backend = 'minduel-local-backend-1'
$prefix = 'minduel-local-'

function Convert-ToMiB([string]$value) {
    if ($value -notmatch '^([0-9.]+)([KMG]iB)$') { throw "Unsupported Docker memory value: $value" }
    $number = [double]$Matches[1]
    $converted = switch ($Matches[2]) {
        'KiB' { $number / 1024 }
        'MiB' { $number }
        'GiB' { $number * 1024 }
    }
    return $converted
}

$observations = @()
for ($sample = 1; $sample -le $Samples; $sample++) {
    $rows = @(docker stats --no-stream --format '{{json .}}' | ForEach-Object { $_ | ConvertFrom-Json })
    if ($LASTEXITCODE -ne 0) { throw 'docker stats failed' }
    $observations += ,$rows
    if ($sample -lt $Samples) { Start-Sleep -Seconds $IntervalSeconds }
}

$backendRows = @($observations | ForEach-Object { $_ } | Where-Object Name -EQ $backend)
if ($backendRows.Count -ne $Samples) { throw "$backend is not running in every sample" }
$backendMemory = ($backendRows | ForEach-Object { Convert-ToMiB (($_.MemUsage -split ' / ')[0]) } | Measure-Object -Average).Average
$backendCpu = ($backendRows | ForEach-Object { [double]$_.CPUPerc.TrimEnd('%') } | Measure-Object -Average).Average
$allRows = $observations[-1] | Where-Object { $_.Name.StartsWith($prefix) }
$totalMemory = ($allRows | ForEach-Object { Convert-ToMiB (($_.MemUsage -split ' / ')[0]) } | Measure-Object -Sum).Sum
$totalCpu = ($allRows | ForEach-Object { [double]$_.CPUPerc.TrimEnd('%') } | Measure-Object -Sum).Sum

$failures = @()
if ($backendMemory -gt 800) { $failures += "backend RSS $([math]::Round($backendMemory)) MiB exceeds 800 MiB" }
if ($backendCpu -gt 2) { $failures += "backend CPU $([math]::Round($backendCpu, 2))% exceeds 2%" }
if ($StackMode -eq 'lean' -and $totalMemory -gt 1536) {
    $failures += "lean stack RSS $([math]::Round($totalMemory)) MiB exceeds 1536 MiB"
}
if ($StackMode -eq 'full' -and $totalCpu -gt 15) {
    $failures += "full stack CPU $([math]::Round($totalCpu, 2))% has not settled below 15%"
}

$metrics = docker exec minduel-local-reverse-proxy-1 /bin/sh -c `
    'wget -qO- http://backend:9000/actuator/prometheus' 2>$null
$metricsText = $metrics -join "`n"
if ($LASTEXITCODE -eq 0 -and $metricsText -match '(?m)^hikaricp_connections_timeout_total\{[^}]+\}\s+([0-9.]+)$') {
    $hikariTimeouts = [double]$Matches[1]
    if ($hikariTimeouts -gt 0) { $failures += "Hikari recorded $hikariTimeouts connection timeouts" }
}

$recentJobErrors = @(docker logs --since 5m $backend 2>&1 | Select-String 'Unexpected error occurred in scheduled task')
if ($recentJobErrors.Count -gt 0) { $failures += "$($recentJobErrors.Count) scheduled-job errors occurred in the last five minutes" }

Write-Host "Backend average: $([math]::Round($backendMemory)) MiB, $([math]::Round($backendCpu, 2))% CPU"
Write-Host "Stack ($StackMode): $([math]::Round($totalMemory)) MiB, $([math]::Round($totalCpu, 2))% CPU across $($allRows.Count) containers"
if ($failures.Count -gt 0) { throw ($failures -join '; ') }
Write-Host 'Local resource budget passed.' -ForegroundColor Green
