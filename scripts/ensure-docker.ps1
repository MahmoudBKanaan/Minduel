#Requires -Version 5.1
<#
.SYNOPSIS
  Ensure Docker Desktop engine is reachable before Testcontainers / local-ci.

.DESCRIPTION
  Root cause of "named pipe disappearing" on this host is usually not a broken pipe
  abstraction — it is the Docker engine process tree stopping:

  - com.docker.service Stopped (often StartType=Manual)
  - LxssManager Stopped (WSL2 backend for Docker Desktop)
  - docker-desktop WSL distro Stopped
  - Docker Desktop UI not running, so npipe dockerDesktopLinuxEngine is gone

  This script starts the required Windows services (when permitted), launches Docker
  Desktop if needed, and waits until `docker ps` succeeds.

.PARAMETER TimeoutSeconds
  Max wait for the engine (default 240).

.EXAMPLE
  .\scripts\ensure-docker.ps1
  docker ps
#>
param(
    [int]$TimeoutSeconds = 240
)

$ErrorActionPreference = "Continue"

function Write-Step([string]$Message) {
    Write-Host "[ensure-docker] $Message"
}

function Test-DockerReady {
    docker ps --format "{{.ID}}" 2>$null | Out-Null
    return ($LASTEXITCODE -eq 0)
}

function Get-DockerPipes {
    try {
        return @(
            Get-ChildItem "\\.\pipe\" -ErrorAction SilentlyContinue |
                Where-Object { $_.Name -match "docker" } |
                ForEach-Object { $_.Name }
        )
    } catch {
        return @()
    }
}

Write-Step "Checking current Docker readiness..."
if (Test-DockerReady) {
    Write-Step "Docker engine already ready."
    docker version
    exit 0
}

# Prefer the Desktop Linux engine pipe used by context desktop-linux.
$desktopPipe = "npipe:////./pipe/dockerDesktopLinuxEngine"
$legacyPipe = "npipe:////./pipe/docker_engine"

Write-Step "Engine not ready. Starting dependencies..."

# WSL backend for Docker Desktop (WSL2).
foreach ($svcName in @("LxssManager", "WSLService", "com.docker.service")) {
    $svc = Get-Service -Name $svcName -ErrorAction SilentlyContinue
    if (-not $svc) {
        Write-Step "Service missing: $svcName"
        continue
    }
    Write-Step ("Service {0}: Status={1} StartType={2}" -f $svc.Name, $svc.Status, $svc.StartType)
    if ($svc.Status -ne "Running") {
        try {
            Start-Service -Name $svc.Name -ErrorAction Stop
            Write-Step "Started $svcName"
        } catch {
            Write-Step "Could not start ${svcName}: $($_.Exception.Message)"
            Write-Step "If access denied, run this script once in an elevated PowerShell."
        }
    }
}

# Warm WSL (docker-desktop distro is the Desktop backend).
try {
    wsl -d docker-desktop -- echo wsl-ok 2>$null | Out-Null
} catch {
    Write-Step "WSL docker-desktop warm failed (may still recover via Desktop UI)."
}

$dockerDesktop = Join-Path $env:ProgramFiles "Docker\Docker\Docker Desktop.exe"
if (Test-Path $dockerDesktop) {
    $runningUi = Get-Process -Name "Docker Desktop" -ErrorAction SilentlyContinue
    if (-not $runningUi) {
        Write-Step "Launching Docker Desktop..."
        Start-Process -FilePath $dockerDesktop -WindowStyle Hidden
    } else {
        Write-Step "Docker Desktop process already present."
    }
} else {
    Write-Step "Docker Desktop.exe not found under Program Files."
}

# Align Testcontainers with Docker Desktop's Windows named pipe layout.
$tcProps = Join-Path $env:USERPROFILE ".testcontainers.properties"
$tcBody = @"
# Managed by minduel/scripts/ensure-docker.ps1
# Docker Desktop (WSL2) exposes dockerDesktopLinuxEngine; legacy docker_engine is a symlink when healthy.
docker.host=$desktopPipe
testcontainers.reuse.enable=true
"@
Set-Content -Path $tcProps -Value $tcBody -Encoding ascii
Write-Step "Wrote $tcProps"

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
while ((Get-Date) -lt $deadline) {
    $pipes = Get-DockerPipes
    if (Test-DockerReady) {
        Write-Step ("READY after wait. pipes=[{0}]" -f ($pipes -join ","))
        docker version
        exit 0
    }
    Write-Step ("waiting... pipes=[{0}]" -f ($pipes -join ","))
    Start-Sleep -Seconds 5
}

Write-Step "FAILED: Docker engine not ready within ${TimeoutSeconds}s."
Write-Step "Inspect: Get-Service com.docker.service,LxssManager; wsl -l -v; Get-Process *docker*"
Write-Step "Avoid Stop-Process on Docker Desktop mid-test — that removes the named pipes intentionally."
exit 1
