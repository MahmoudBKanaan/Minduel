[CmdletBinding()]
param(
    [string]$Serial,
    [string]$LanIp,
    [ValidateRange(1, 5)]
    [int]$StartupAttempts = 2,
    [switch]$SkipCertificateSetup,
    [switch]$GrantMicrophone,
    [switch]$OpenAdminPortal,
    [switch]$RebuildServices,
    [ValidateSet('lean', 'full')]
    [string]$StackMode = 'lean',
    [ValidateRange(30, 600)]
    [int]$DeviceWaitSeconds = 60,
    [ValidateRange(60, 1200)]
    [int]$AndroidStudioWaitSeconds = 600
)

<#
.SYNOPSIS
Starts the lean local Minduel stack by default, opens Android Studio, and uses its app
Run configuration to deploy com.minduel with Live Edit to one USB phone.

.EXAMPLE
./start-minduel.ps1

.EXAMPLE
./start-minduel.ps1 -Serial ZY22F2BVM4 -LanIp 192.168.8.3 -OpenAdminPortal

.NOTES
Existing backend/service/SPA images are reused for everyday startup. Supply
-RebuildServices after source changes to refresh them. Android Studio owns the
debug build, installation, app launch, and Live Edit attachment; the script
checks the IDE configuration and its log before reporting success. Logs are
saved under build/local-launch. Exit 0 means startup, deployment, launch, and
Live Edit attachment succeeded; exit 1 means failure.
#>

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$RepositoryRoot = $PSScriptRoot
$LogDirectory = Join-Path $RepositoryRoot 'build\local-launch'
$Timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$LogPath = Join-Path $LogDirectory "phone-launch-$Timestamp.log"
$TranscriptStarted = $false
$LaunchLock = $null
$OriginalEnvironment = @{}
foreach ($name in @('Path', 'JAVA_HOME', 'OPENSSL_CONF')) {
    $OriginalEnvironment[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}

# Use Process rather than PowerShell's native stderr pipeline. Windows PowerShell
# 5.1 otherwise turns expected Docker/adb failures into terminating errors before
# the caller can inspect the exit code and recover.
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

function Write-Step {
    param([string]$Message)
    Write-Host "`n==> $Message" -ForegroundColor Cyan
}

function Invoke-Checked {
    param(
        [Parameter(Mandatory)][string]$FilePath,
        [string[]]$ArgumentList = @(),
        [Parameter(Mandatory)][string]$Description,
        [int]$Attempts = 1,
        [int]$InitialDelaySeconds = 2,
        [int]$TimeoutSeconds = 120,
        [string]$WorkingDirectory = $RepositoryRoot
    )

    for ($attempt = 1; $attempt -le $Attempts; $attempt++) {
        Write-Host "+ $Description (attempt $attempt/$Attempts)"
        try {
            $result = Invoke-Native -FilePath $FilePath -ArgumentList $ArgumentList `
                -TimeoutSeconds $TimeoutSeconds -WorkingDirectory $WorkingDirectory
            if ($result.Output) { Write-Host $result.Output }
            if ($result.ExitCode -eq 0) { return }
            $failure = "exit code $($result.ExitCode)"
        } catch { $failure = $_.Exception.Message }
        if ($attempt -lt $Attempts) {
            $delay = [Math]::Min(15, $InitialDelaySeconds * [Math]::Pow(2, $attempt - 1))
            Write-Warning "$Description failed ($failure); retrying in $delay seconds."
            Start-Sleep -Seconds $delay
        }
    }
    throw "$Description failed after $Attempts attempt(s): $failure"
}

function Find-CommandPath {
    param([Parameter(Mandatory)][string]$Name)
    $command = Get-Command $Name -ErrorAction SilentlyContinue
    if ($command) { return $command.Source }
    return $null
}

function Find-Adb {
    $fromPath = Find-CommandPath 'adb'
    if ($fromPath) { return $fromPath }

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

function Find-OpenSsl {
    $fromPath = Find-CommandPath 'openssl'
    if ($fromPath) { return $fromPath }

    $candidates = @(
        (Join-Path $env:ProgramFiles 'Git\mingw64\bin\openssl.exe'),
        (Join-Path $env:ProgramFiles 'Git\usr\bin\openssl.exe')
    )
    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate) { return $candidate }
    }
    throw 'OpenSSL was not found. Install Git for Windows/OpenSSL or add openssl to PATH.'
}

function Find-Python {
    $candidates = [System.Collections.Generic.List[string]]::new()
    $fromPath = Find-CommandPath 'python'
    if ($fromPath) { $candidates.Add($fromPath) }
    $candidates.Add((Join-Path $RepositoryRoot '.venv\Scripts\python.exe'))
    $candidates.Add((Join-Path $env:LOCALAPPDATA 'Programs\Python\Python313\python.exe'))
    $candidates.Add((Join-Path $env:LOCALAPPDATA 'Programs\Python\Python312\python.exe'))
    $launcher = Find-CommandPath 'py'
    if ($launcher) {
        ((Invoke-Native $launcher @('-0p')).Output -split "`r?`n") | ForEach-Object {
            if ($_ -match '([A-Za-z]:\\[^\r\n]+python\.exe)\s*$') { $candidates.Add($Matches[1]) }
        }
    }
    foreach ($candidate in $candidates | Select-Object -Unique) {
        if (-not (Test-Path -LiteralPath $candidate)) { continue }
        $probe = Invoke-Native $candidate @((Join-Path $RepositoryRoot 'scripts\local_stack.py'), '--help')
        if ($probe.ExitCode -eq 0) { return $candidate }
    }
    throw 'A Python 3 runtime capable of loading the project scripts was not found. Install Python 3.12/3.13 or create .venv.'
}

function Test-PrivateIpv4 {
    param([string]$Address)
    $parsed = $null
    if (-not [Net.IPAddress]::TryParse($Address, [ref]$parsed)) { return $false }
    if ($parsed.AddressFamily -ne [Net.Sockets.AddressFamily]::InterNetwork) { return $false }
    $bytes = $parsed.GetAddressBytes()
    return ($bytes[0] -eq 10) -or
        ($bytes[0] -eq 172 -and $bytes[1] -ge 16 -and $bytes[1] -le 31) -or
        ($bytes[0] -eq 192 -and $bytes[1] -eq 168)
}

function Find-LanIp {
    $routes = @(Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction SilentlyContinue |
        Where-Object { $_.State -eq 'Alive' } |
        Sort-Object @{ Expression = { $_.RouteMetric + $_.InterfaceMetric } })
    foreach ($route in $routes) {
        $addresses = @(Get-NetIPAddress -InterfaceIndex $route.InterfaceIndex -AddressFamily IPv4 -ErrorAction SilentlyContinue |
            Where-Object { $_.AddressState -eq 'Preferred' })
        foreach ($address in $addresses) {
            if (Test-PrivateIpv4 $address.IPAddress) { return $address.IPAddress }
        }
    }
    throw 'Could not detect a private LAN IPv4 address. Supply one explicitly with -LanIp.'
}

function Test-IsAdministrator {
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
    $principal = [Security.Principal.WindowsPrincipal]::new($identity)
    return $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

function Test-WorkstationHostMapping {
    param([string]$Address)
    try {
        foreach ($hostname in @('api.minduel.local', 'admin.minduel.local', 'livekit.minduel.local', 'turn.minduel.local', 'grafana.minduel.local')) {
            $resolved = @([Net.Dns]::GetHostAddresses($hostname) |
                Where-Object { $_.AddressFamily -eq [Net.Sockets.AddressFamily]::InterNetwork } |
                ForEach-Object IPAddressToString)
            if ($Address -notin $resolved) { return $false }
        }
        return $true
    } catch {
        return $false
    }
}

function Set-WorkstationHostMapping {
    param([string]$Address)
    $configurationScript = Join-Path $RepositoryRoot 'scripts\configure-local-hosts.ps1'
    if (Test-IsAdministrator) {
        Invoke-Checked -FilePath 'powershell.exe' -ArgumentList @(
            '-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $configurationScript, '-Address', $Address
        ) -Description 'Configure workstation Minduel host names'
    } else {
        Write-Host 'Windows administrator approval is required once to configure local host names.'
        $elevatedArguments = "-NoProfile -ExecutionPolicy Bypass -File `"$configurationScript`" -Address `"$Address`""
        $process = Start-Process -FilePath 'powershell.exe' -ArgumentList $elevatedArguments `
            -Verb RunAs -Wait -PassThru -WindowStyle Hidden
        if ($process.ExitCode -ne 0) {
            throw "Elevated host-name configuration failed with exit code $($process.ExitCode)."
        }
    }
    [Net.Dns]::GetHostEntry('api.minduel.local') | Out-Null
    if (-not (Test-WorkstationHostMapping $Address)) {
        throw "api.minduel.local does not resolve to $Address after host configuration."
    }
}

function Select-Phone {
    $watch = [Diagnostics.Stopwatch]::StartNew()
    do {
        $probe = Invoke-Native $adb @('devices', '-l') -TimeoutSeconds 15
        if ($probe.ExitCode -eq 0) {
            $devices = @($probe.Output -split "`r?`n" | Where-Object {
                $_ -match '^\S+\s+device(?:\s|$)' -and $_ -notmatch '^emulator-'
            } | ForEach-Object { ($_ -split '\s+')[0] })
            if ($Serial -and $Serial -in $devices) { return $Serial }
            if (-not $Serial -and $devices.Count -eq 1) { return $devices[0] }
            if (-not $Serial -and $devices.Count -gt 1) {
                throw "Multiple phones are connected. Supply -Serial. Found: $($devices -join ', ')"
            }
        }
        Write-Host 'Waiting for the USB phone. Unlock it and accept USB debugging if prompted...'
        Start-Sleep -Seconds 3
    } while ($watch.Elapsed.TotalSeconds -lt $DeviceWaitSeconds)
    throw "No authorized phone matched '$Serial' within $DeviceWaitSeconds seconds. Services remain running; reconnect the USB phone and rerun."
}

function Test-AppInstalled {
    # A transport/package-manager error must NEVER trigger an APK build or install.
    $probe = Invoke-Native $adb @('-s', $selectedDevice, 'shell', 'pm', 'list', 'packages', $applicationId)
    if ($probe.ExitCode -ne 0 -or $probe.Output -match '(?im)^(Error|Failure|Exception)') {
        throw "Could not query installed apps on $selectedDevice. $($probe.Output)"
    }
    return ($probe.Output -split "`r?`n") -contains "package:$applicationId"
}

function Test-RunningStackHealthy {
    $expected = @(
        'minduel-local-admin-web-1', 'minduel-local-backend-1', 'minduel-local-coturn-1',
        'minduel-local-livekit-1', 'minduel-local-mail-capture-1',
        'minduel-local-postgres-1',
        'minduel-local-redis-1', 'minduel-local-reverse-proxy-1'
    )
    if ($StackMode -eq 'full') {
        $expected += @(
            'minduel-local-grafana-1', 'minduel-local-loki-1',
            'minduel-local-otel-collector-1', 'minduel-local-prometheus-1'
        )
    }
    try {
        $probe = Invoke-Native $docker @(
            'ps', '--filter', 'label=com.docker.compose.project=minduel-local',
            '--format', '{{.Names}}|{{.Status}}'
        ) -TimeoutSeconds 120
    } catch {
        Write-Host "Could not verify the existing service inventory: $($_.Exception.Message)"
        return $false
    }
    if ($probe.ExitCode -ne 0) { return $false }
    $healthyNames = @($probe.Output -split "`r?`n" | ForEach-Object {
        if ($_ -match '^([^|]+)\|.*\(healthy\)') { $Matches[1] }
    })
    return @($expected | Where-Object { $_ -notin $healthyNames }).Count -eq 0
}

function Find-AndroidStudio {
    $running = @(Get-Process -Name 'studio64' -ErrorAction SilentlyContinue |
        Where-Object { $_.Path -and (Test-Path -LiteralPath $_.Path -PathType Leaf) } |
        Select-Object -First 1)
    if ($running.Count) { return $running[0].Path }

    $candidates = [System.Collections.Generic.List[string]]::new()
    if ($env:ANDROID_STUDIO_HOME) {
        $candidates.Add((Join-Path $env:ANDROID_STUDIO_HOME 'bin\studio64.exe'))
    }
    $candidates.Add('D:\ProgramFiles\AndroidStudio\bin\studio64.exe')
    if ($env:ProgramFiles) {
        $candidates.Add((Join-Path $env:ProgramFiles 'Android\Android Studio\bin\studio64.exe'))
    }
    if ($env:LOCALAPPDATA) {
        $candidates.Add((Join-Path $env:LOCALAPPDATA 'Programs\Android Studio\bin\studio64.exe'))
    }
    foreach ($candidate in $candidates | Select-Object -Unique) {
        if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
    }
    throw 'Android Studio was not found. Install it or set ANDROID_STUDIO_HOME.'
}

function Find-AndroidStudioIdeaLog {
    $googleRoot = Join-Path $env:LOCALAPPDATA 'Google'
    $logs = @(Get-ChildItem -LiteralPath $googleRoot -Directory -Filter 'AndroidStudio*' -ErrorAction SilentlyContinue |
        ForEach-Object { Get-Item -LiteralPath (Join-Path $_.FullName 'log\idea.log') -ErrorAction SilentlyContinue } |
        Sort-Object LastWriteTimeUtc -Descending)
    if (-not $logs.Count) { return $null }
    return $logs[0].FullName
}

function Assert-LiveEditAutomatic {
    param([Parameter(Mandatory)][string]$IdeaLog)
    $versionDirectory = Split-Path (Split-Path $IdeaLog -Parent) -Parent
    $versionName = Split-Path $versionDirectory -Leaf
    $settingsPath = Join-Path $env:APPDATA "Google\$versionName\options\other.xml"
    if (-not (Test-Path -LiteralPath $settingsPath -PathType Leaf)) {
        throw "Android Studio Live Edit settings were not found at $settingsPath. In Android Studio, open Settings > Editor > Live Edit and select Automatically update the running application."
    }
    [xml]$settings = Get-Content -LiteralPath $settingsPath -Raw
    $trigger = $settings.SelectSingleNode("//component[@name='LiveEditConfiguration']/option[@name='leTriggerMode']")
    if (-not $trigger -or $trigger.value -ne 'AUTOMATIC') {
        throw 'Live Edit is not automatic. In Android Studio, open Settings > Editor > Live Edit and select Automatically update the running application.'
    }
    Write-Host "Verified Android Studio Live Edit mode: AUTOMATIC ($settingsPath)"
}

function Assert-AndroidStudioRunConfiguration {
    $workspace = Join-Path $RepositoryRoot 'android\.idea\workspace.xml'
    if (-not (Test-Path -LiteralPath $workspace -PathType Leaf)) {
        throw 'Android Studio has not created the project app Run configuration yet. Open the android project once, wait for Gradle sync, select app, and rerun this script.'
    }
    $source = Get-Content -LiteralPath $workspace -Raw
    $hasAppConfiguration = $source -match '<configuration\s+name="app"\s+type="AndroidRunConfigurationType"' -and
        $source -match '<module\s+name="minduel-android\.app"\s*/>'
    if (-not $hasAppConfiguration) {
        throw 'The Android Studio app Run configuration is missing or targets the wrong module. Select app (minduel-android.app) in the Android Studio toolbar, then rerun this script.'
    }
}

function Start-AndroidStudioProject {
    param([Parameter(Mandatory)][string]$StudioPath)
    $projectProcess = @(Get-Process -Name 'studio64' -ErrorAction SilentlyContinue |
        Where-Object { $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -match 'minduel-android' } |
        Select-Object -First 1)
    if ($projectProcess.Count) {
        Write-Host "Using the open Android Studio project: $($projectProcess[0].MainWindowTitle)"
        return $projectProcess[0]
    }

    $androidProject = Join-Path $RepositoryRoot 'android'
    Write-Host "Opening Android Studio project $androidProject..."
    Start-Process -FilePath $StudioPath -ArgumentList ('"' + $androidProject + '"') | Out-Null
    $watch = [Diagnostics.Stopwatch]::StartNew()
    while ($watch.Elapsed.TotalSeconds -lt 300) {
        Start-Sleep -Seconds 2
        $projectProcess = @(Get-Process -Name 'studio64' -ErrorAction SilentlyContinue |
            Where-Object { $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -match 'minduel-android' } |
            Select-Object -First 1)
        if ($projectProcess.Count) { return $projectProcess[0] }
        if (([int]$watch.Elapsed.TotalSeconds) % 20 -lt 2) {
            Write-Host "  Waiting for the Minduel Android Studio window ($([int]$watch.Elapsed.TotalSeconds)s)..."
        }
    }
    throw 'The Minduel Android Studio project did not become ready within five minutes.'
}

function Read-IdeaLogDelta {
    param([Parameter(Mandatory)][string]$Path, [Parameter(Mandatory)][long]$Offset)
    $stream = [IO.File]::Open($Path, 'Open', 'Read', 'ReadWrite')
    try {
        if ($stream.Length -lt $Offset) { $Offset = 0 }
        $null = $stream.Seek($Offset, [IO.SeekOrigin]::Begin)
        $remaining = [int]($stream.Length - $Offset)
        $buffer = New-Object byte[] $remaining
        $read = 0
        while ($read -lt $remaining) {
            $count = $stream.Read($buffer, $read, $remaining - $read)
            if ($count -eq 0) { break }
            $read += $count
        }
        return [pscustomobject]@{
            Text = if ($read) { [Text.Encoding]::UTF8.GetString($buffer, 0, $read) } else { '' }
            Offset = $Offset + $read
        }
    } finally {
        $stream.Dispose()
    }
}

function Invoke-AndroidStudioRun {
    param(
        [Parameter(Mandatory)][Diagnostics.Process]$StudioProcess,
        [Parameter(Mandatory)][string]$IdeaLog
    )
    $logOffset = (Get-Item -LiteralPath $IdeaLog).Length
    $freshLog = ''
    $shell = New-Object -ComObject WScript.Shell
    if (-not $shell.AppActivate($StudioProcess.Id)) {
        throw 'Could not activate the Minduel Android Studio window.'
    }
    Start-Sleep -Milliseconds 750
    # Shift+F10 invokes the selected Android Studio Run configuration. This is
    # deliberately not replaced with adb install/start: the IDE must own the
    # deployment in order to create and maintain the Live Edit monitor.
    $shell.SendKeys('+{F10}')
    Write-Host 'Invoked Android Studio Run (app). Waiting for deployment and Live Edit...'

    $watch = [Diagnostics.Stopwatch]::StartNew()
    $nextUpdate = 20
    while ($watch.Elapsed.TotalSeconds -lt $AndroidStudioWaitSeconds) {
        Start-Sleep -Seconds 2
        $delta = Read-IdeaLogDelta -Path $IdeaLog -Offset $logOffset
        $logOffset = $delta.Offset
        if ($delta.Text) { $freshLog += $delta.Text }

        if ($freshLog -match 'Installing application:\s+com\.minduel\.(?:lan|academic|rtl)\b' -or
            $freshLog -match 'targeting app com\.minduel\.(?:lan|academic|rtl)\b') {
            throw 'Android Studio ran the wrong app flavor. Select the app configuration for com.minduel and rerun the script.'
        }
        $standardApk = $freshLog -match 'app-production-standardLayout-debug\.apk'
        $standardPackage = $freshLog -match '(?:Installing application:\s+com\.minduel\b|GradleApkProvider[^\r\n]*com\.minduel\s*=>)'
        $correctDevice = $freshLog -match ('Full deploy on\s+' + [regex]::Escape($selectedDevice) + '\b')
        $liveEditMonitor = $freshLog -match 'Creating monitor for project minduel-android targeting app com\.minduel\b'
        if ($standardApk -and $standardPackage -and $correctDevice -and $liveEditMonitor) {
            $pidProbe = Invoke-Native $adb @('-s', $selectedDevice, 'shell', 'pidof', $applicationId)
            if ($pidProbe.ExitCode -ne 0 -or -not $pidProbe.Output.Trim()) {
                throw "Android Studio reported deployment, but $applicationId is not running on $selectedDevice."
            }
            Write-Host "Verified standard debug APK, running PID $($pidProbe.Output.Trim()), and a fresh Live Edit monitor." -ForegroundColor Green
            return
        }
        if ($watch.Elapsed.TotalSeconds -ge $nextUpdate) {
            Write-Host "  Android Studio is still building/deploying ($([int]$watch.Elapsed.TotalSeconds)s)..."
            $nextUpdate += 20
        }
    }
    $tail = (($freshLog -split "`r?`n") | Select-Object -Last 25) -join "`n"
    throw "Android Studio did not confirm the standard debug deployment and Live Edit monitor within $AndroidStudioWaitSeconds seconds. Recent IDE output:`n$tail"
}

try {
    New-Item -ItemType Directory -Path $LogDirectory -Force | Out-Null
    try {
        $LaunchLock = [IO.File]::Open((Join-Path $LogDirectory 'launcher.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
    } catch { throw 'Another Minduel launcher is running. Wait for it to finish before starting again.' }
    try {
        Start-Transcript -LiteralPath $LogPath -Force | Out-Null
        $TranscriptStarted = $true
    } catch {
        Write-Warning "Could not start a transcript at $LogPath. Continuing without it."
    }

    Write-Step 'Checking required tools'
    $docker = Find-CommandPath 'docker'
    if (-not $docker) { throw 'Docker CLI was not found. Install or repair Docker Desktop.' }
    $adb = Find-Adb
    $python = Find-Python
    $openssl = Find-OpenSsl
    $opensslDirectory = Split-Path -Parent $openssl
    $env:Path = "$(Split-Path -Parent $adb);$opensslDirectory;$env:Path"
    $opensslRoot = Split-Path -Parent $opensslDirectory
    $opensslConfigs = @(
        (Join-Path $opensslRoot 'etc\ssl\openssl.cnf'),
        (Join-Path $opensslRoot 'ssl\openssl.cnf')
    )
    $opensslConfig = $opensslConfigs | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
    if ($opensslConfig) {
        $env:OPENSSL_CONF = $opensslConfig
    } elseif ($env:OPENSSL_CONF -and -not (Test-Path -LiteralPath $env:OPENSSL_CONF)) {
        Remove-Item Env:OPENSSL_CONF
    }
    $applicationId = 'com.minduel'

    if (-not $LanIp) { $LanIp = Find-LanIp }
    if (-not (Test-PrivateIpv4 $LanIp)) { throw "LanIp '$LanIp' is not a private IPv4 address." }
    $hostOwnsAddress = @(Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
        Where-Object IPAddress -EQ $LanIp).Count -gt 0
    if (-not $hostOwnsAddress) { throw "LanIp '$LanIp' is not assigned to this workstation." }

    Write-Host "Using workstation LAN address $LanIp."

    Write-Step 'Starting Docker Desktop if necessary'
    if (-not (Get-Process -Name 'Docker Desktop' -ErrorAction SilentlyContinue)) {
        $dockerDesktop = Join-Path $env:ProgramFiles 'Docker\Docker\Docker Desktop.exe'
        if (-not (Test-Path -LiteralPath $dockerDesktop)) {
            throw 'Docker Desktop is not running and its executable could not be found.'
        }
        Start-Process -FilePath $dockerDesktop -WindowStyle Hidden
        Write-Host 'Docker Desktop was started; its bounded service check will wait for the engine.'
        Start-Sleep -Seconds 10
    } else {
        Write-Host 'Docker Desktop is already running.'
    }

    Write-Step 'Preparing LAN configuration and local TLS'
    Invoke-Checked -FilePath $python -ArgumentList @(
        (Join-Path $RepositoryRoot 'scripts\create_local_env.py'), '--profile', 'lan', '--lan-ip', $LanIp
    ) -Description 'Generate or update the ignored LAN environment'
    $tlsDirectory = Join-Path $RepositoryRoot 'build\local-tls'
    $tlsRequired = @('ca.crt', 'ca.key', 'tls.crt', 'tls.key')
    $tlsExisting = @($tlsRequired | Where-Object { Test-Path -LiteralPath (Join-Path $tlsDirectory $_) })
    $tlsArguments = @((Join-Path $RepositoryRoot 'scripts\create-local-tls.py'))
    if ($tlsExisting.Count -gt 0 -and $tlsExisting.Count -lt $tlsRequired.Count) {
        Write-Warning 'Partial local TLS material was found; regenerating the disposable local certificates.'
        $tlsArguments += '--force'
    }
    Invoke-Checked -FilePath $python -ArgumentList $tlsArguments `
        -Description 'Create or verify local TLS certificates'

    if (-not (Test-WorkstationHostMapping $LanIp)) {
        Set-WorkstationHostMapping -Address $LanIp
    } else {
        Write-Host "Workstation Minduel host names already resolve to $LanIp."
    }

    if (-not $SkipCertificateSetup) {
        Invoke-Checked -FilePath 'powershell.exe' -ArgumentList @(
            '-NoProfile', '-ExecutionPolicy', 'Bypass', '-File',
            (Join-Path $RepositoryRoot 'scripts\trust-local-ca.ps1')
        ) -Description 'Trust the local CA on Windows'
    }

    Write-Step 'Starting backend, databases, media, observability, and management SPA'
    $stackAlreadyHealthy = $false
    if (-not $RebuildServices) {
        $stackAlreadyHealthy = Test-RunningStackHealthy
        if ($stackAlreadyHealthy) {
            Write-Host "All Minduel $StackMode-mode services are already healthy; reusing them without rebuilding or reseeding."
        }
    }
    if (-not $stackAlreadyHealthy) {
        $stackArguments = @(
            (Join-Path $RepositoryRoot 'scripts\local_stack.py'), 'start', '--profile', 'lan', '--lan-ip', $LanIp,
            '--mode', $StackMode
        )
        if (-not $RebuildServices) { $stackArguments += '--build-missing' }
        Invoke-Checked -FilePath $python -ArgumentList $stackArguments `
            -Description 'Start the complete Minduel local stack' -Attempts $StartupAttempts -InitialDelaySeconds 5 -TimeoutSeconds 1800
    }
    if (-not $stackAlreadyHealthy) {
        Invoke-Checked -FilePath $python -ArgumentList @(
            (Join-Path $RepositoryRoot 'scripts\local_stack.py'), 'status', '--strict'
        ) -Description 'Verify all local services and backend readiness' -Attempts 3 -InitialDelaySeconds 3
    }

    if ($OpenAdminPortal) { Start-Process 'https://admin.minduel.local' }
    Write-Step 'Selecting the USB phone'
    Invoke-Checked $adb @('start-server') -Description 'Start Android debugging bridge' -Attempts 2
    $selectedDevice = Select-Phone
    Write-Step 'Configuring the USB API tunnel'
    Invoke-Checked $adb @('-s', $selectedDevice, 'reverse', 'tcp:8088', 'tcp:8088') `
        -Description 'Forward the standard debug app API to the local Minduel reverse proxy' -Attempts 2
    Invoke-Checked $adb @('-s', $selectedDevice, 'reverse', 'tcp:7880', 'tcp:7880') `
        -Description 'Forward the standard debug app LiveKit signaling connection' -Attempts 2
    Invoke-Checked $adb @('-s', $selectedDevice, 'reverse', 'tcp:8443', 'tcp:443') `
        -Description 'Forward phone HTTPS to the local Minduel reverse proxy' -Attempts 2
    if (-not $SkipCertificateSetup) {
        Invoke-Checked $adb @('-s', $selectedDevice, 'push', (Join-Path $tlsDirectory 'ca.crt'), '/sdcard/Download/minduel-local-ca.crt') `
            -Description 'Copy the local CA to phone Downloads' -Attempts 2
        Write-Host 'Copied the public local CA to Downloads for inspection.'
    }

    Write-Step 'Opening Android Studio and attaching Live Edit'
    Assert-AndroidStudioRunConfiguration
    $studio = Find-AndroidStudio
    $studioProcess = Start-AndroidStudioProject -StudioPath $studio
    $ideaLog = Find-AndroidStudioIdeaLog
    if (-not $ideaLog) {
        throw 'Android Studio idea.log was not found after opening the project.'
    }
    Assert-LiveEditAutomatic -IdeaLog $ideaLog
    Invoke-AndroidStudioRun -StudioProcess $studioProcess -IdeaLog $ideaLog

    if ($GrantMicrophone) {
        Invoke-Checked -FilePath $adb -ArgumentList @(
            '-s', $selectedDevice, 'shell', 'pm', 'grant', $applicationId, 'android.permission.RECORD_AUDIO'
        ) -Description 'Grant the microphone permission'
    }
    if (-not (Test-AppInstalled)) { throw "Android Studio did not install $applicationId." }

    Write-Host "`nServices are healthy, Android Studio launched the app, and Live Edit is attached." -ForegroundColor Green
    Write-Host "Phone:       $selectedDevice ($applicationId)"
    Write-Host 'Admin SPA:   https://admin.minduel.local'
    Write-Host 'API:         https://api.minduel.local'
    Write-Host "LAN address: $LanIp"
    Write-Host "Stack mode:  $StackMode"
    Write-Host "Log:         $LogPath"
} catch {
    Write-Error $_ -ErrorAction Continue
    Write-Host "Diagnostic log: $LogPath" -ForegroundColor Yellow
    exit 1
} finally {
    foreach ($name in $OriginalEnvironment.Keys) {
        [Environment]::SetEnvironmentVariable($name, $OriginalEnvironment[$name], 'Process')
    }
    if ($TranscriptStarted) {
        try { Stop-Transcript | Out-Null } catch { }
    }
    if ($LaunchLock) { $LaunchLock.Dispose() }
}
