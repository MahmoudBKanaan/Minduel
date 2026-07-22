$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '../infrastructure/terraform')).Path
$runners = Get-ChildItem -LiteralPath $root -Recurse -Filter run.ps1 -File | Sort-Object FullName
if ($runners.Count -eq 0) { throw 'No Terraform test runners found.' }
foreach ($runner in $runners) {
    Write-Host "Terraform CI: $($runner.FullName)"
    & $runner.FullName
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
