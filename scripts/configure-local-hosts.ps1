[CmdletBinding(SupportsShouldProcess)]
param(
    [ValidateNotNullOrEmpty()]
    [string]$Address = '127.0.0.1'
)

$ErrorActionPreference = 'Stop'
$hostsPath = Join-Path $env:SystemRoot 'System32\drivers\etc\hosts'
$beginMarker = '# BEGIN MINDUEL LOCAL'
$endMarker = '# END MINDUEL LOCAL'
$hostnames = @(
    'api.minduel.local',
    'admin.minduel.local',
    'livekit.minduel.local',
    'turn.minduel.local',
    'grafana.minduel.local'
)

$identity = [Security.Principal.WindowsIdentity]::GetCurrent()
$principal = [Security.Principal.WindowsPrincipal]::new($identity)
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    throw 'Run this script from an elevated PowerShell window so it can update the Windows hosts file.'
}

$content = Get-Content -LiteralPath $hostsPath -Raw
$pattern = "(?ms)^$([regex]::Escape($beginMarker))\r?\n.*?^$([regex]::Escape($endMarker))\r?\n?"
$content = [regex]::Replace($content, $pattern, '').TrimEnd()
$block = @($beginMarker) + ($hostnames | ForEach-Object { "$Address`t$_" }) + @($endMarker)
$updated = $content + [Environment]::NewLine + ($block -join [Environment]::NewLine) + [Environment]::NewLine

if ($PSCmdlet.ShouldProcess($hostsPath, "map Minduel local hostnames to $Address")) {
    Set-Content -LiteralPath $hostsPath -Value $updated -Encoding ascii
    Clear-DnsClientCache
    Write-Host "Configured Minduel local hostnames at $Address."
}
