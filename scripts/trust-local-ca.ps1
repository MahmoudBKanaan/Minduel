[CmdletBinding()]
param(
    [string]$AndroidSerial,
    [switch]$InstallOnRootedEmulator
)

$ErrorActionPreference = 'Stop'
$repositoryRoot = Split-Path -Parent $PSScriptRoot
$caPath = Join-Path $repositoryRoot 'build\local-tls\ca.crt'
if (-not (Test-Path -LiteralPath $caPath)) {
    throw "Missing $caPath. Run 'py -3 scripts/create-local-tls.py' first."
}

$certificate = [System.Security.Cryptography.X509Certificates.X509Certificate2]::new($caPath)
$existing = Get-ChildItem Cert:\CurrentUser\Root | Where-Object Thumbprint -eq $certificate.Thumbprint
if (-not $existing) {
    Import-Certificate -FilePath $caPath -CertStoreLocation Cert:\CurrentUser\Root | Out-Null
    Write-Host 'Trusted the Minduel local CA for the current Windows user and browsers using the Windows trust store.'
} else {
    Write-Host 'The current Minduel local CA is already trusted for this Windows user.'
}

if (-not $AndroidSerial) {
    Write-Host 'No Android serial was supplied; browser trust is complete.'
    Write-Host "For Android, rerun with -AndroidSerial <adb-serial>."
    exit 0
}

$adb = Get-Command adb -ErrorAction SilentlyContinue
if (-not $adb) {
    throw 'adb is required when -AndroidSerial is supplied. Add the Android SDK platform-tools directory to PATH.'
}

& $adb.Source -s $AndroidSerial push $caPath /sdcard/Download/minduel-local-ca.crt
if ($LASTEXITCODE -ne 0) { throw "Failed to copy the CA to Android device $AndroidSerial." }

if (-not $InstallOnRootedEmulator) {
    Write-Host 'CA copied to Downloads. Install it as a CA certificate in Android Settings, then relaunch Minduel.'
    exit 0
}

$openssl = Get-Command openssl -ErrorAction SilentlyContinue
if (-not $openssl) { throw 'OpenSSL is required for rooted-emulator system trust installation.' }
$hash = (& $openssl.Source x509 -in $caPath -subject_hash_old -noout).Trim()
if ($LASTEXITCODE -ne 0 -or -not $hash) { throw 'Could not calculate the Android certificate hash.' }

& $adb.Source -s $AndroidSerial root
if ($LASTEXITCODE -ne 0) { throw 'adb root failed. Use an AOSP emulator image or install the user CA manually.' }
& $adb.Source -s $AndroidSerial remount
if ($LASTEXITCODE -ne 0) { throw 'adb remount failed. Use an AOSP emulator image or install the user CA manually.' }
& $adb.Source -s $AndroidSerial push $caPath "/system/etc/security/cacerts/$hash.0"
if ($LASTEXITCODE -ne 0) { throw 'Failed to install the CA in the emulator system trust store.' }
& $adb.Source -s $AndroidSerial shell chmod 644 "/system/etc/security/cacerts/$hash.0"
& $adb.Source -s $AndroidSerial reboot
Write-Host "Installed the Minduel local CA on rooted emulator $AndroidSerial and requested a reboot."
