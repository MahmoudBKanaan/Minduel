[CmdletBinding()]
param(
    [Parameter(Mandatory = $true, Position = 0)][string]$RepositoryUrl,
    [Parameter(Mandatory = $true, Position = 1)][string]$ReleaseTag,
    [Parameter(Mandatory = $true, Position = 2)][string]$ExpectedCommit,
    [Parameter(Mandatory = $true, Position = 3)][string]$ExpectedSourceTarSha256
)

$ErrorActionPreference = 'Stop'
if ($ReleaseTag -notmatch '^v[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.-]+)?$' -or
    $ExpectedCommit -notmatch '^[0-9a-f]{40}$' -or
    $ExpectedSourceTarSha256 -notmatch '^[0-9a-f]{64}$') {
    Write-Error 'Invalid signed tag, commit SHA, or source archive SHA-256.'
    exit 2
}

foreach ($prerequisite in @('git', 'java', 'node', 'pnpm', 'python', 'terraform')) {
    if (-not (Get-Command $prerequisite -ErrorAction SilentlyContinue)) {
        Write-Error "Documented prerequisite is unavailable: $prerequisite"
        exit 1
    }
}

$workDirectory = Join-Path ([System.IO.Path]::GetTempPath()) ("minduel-empty-build-" + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $workDirectory | Out-Null
try {
    $repository = Join-Path $workDirectory 'repository'
    & git clone --no-checkout --filter=blob:none -- $RepositoryUrl $repository
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Push-Location $repository
    try {
        & git fetch --force --tags origin "refs/tags/${ReleaseTag}:refs/tags/${ReleaseTag}"
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        & git tag -v $ReleaseTag
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        $actualCommit = (& git rev-parse "${ReleaseTag}^{commit}").Trim()
        if ($LASTEXITCODE -ne 0 -or $actualCommit -cne $ExpectedCommit) {
            Write-Error 'Signed tag does not resolve to the expected commit.'
            exit 1
        }
        & git checkout --detach $ExpectedCommit
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        & git fsck --full
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

        $archive = Join-Path $workDirectory 'source.tar'
        & git archive --format=tar --output=$archive $ReleaseTag
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        $actualArchiveSha256 = (Get-FileHash -Algorithm SHA256 -LiteralPath $archive).Hash.ToLowerInvariant()
        if ($actualArchiveSha256 -cne $ExpectedSourceTarSha256) {
            Write-Error 'Source archive checksum mismatch.'
            exit 1
        }

        & python tools/dependencies/validate_versions.py
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        & pnpm --dir admin-web install --frozen-lockfile
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        Push-Location backend
        try { & .\mvnw.cmd --batch-mode dependency:go-offline; if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE } }
        finally { Pop-Location }
        Push-Location android
        try { & .\gradlew.bat --no-daemon dependencies; if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE } }
        finally { Pop-Location }

        foreach ($script in @('bootstrap.ps1', 'build-all.ps1', 'lint-all.ps1')) {
            & (Join-Path 'scripts' $script)
            if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        }
        & python -m pytest tests tools/traceability tools/release tools/policy tools/evidence tools/containers
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        Push-Location backend
        try { & .\mvnw.cmd --batch-mode test; if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE } }
        finally { Pop-Location }
        Push-Location android
        try { & .\gradlew.bat --no-daemon test; if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE } }
        finally { Pop-Location }
        & pnpm --dir admin-web test
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
    finally {
        Pop-Location
    }
}
finally {
    $resolvedTemp = [System.IO.Path]::GetFullPath([System.IO.Path]::GetTempPath())
    $resolvedWork = [System.IO.Path]::GetFullPath($workDirectory)
    if ($resolvedWork.StartsWith($resolvedTemp, [System.StringComparison]::OrdinalIgnoreCase) -and
        (Split-Path -Leaf $resolvedWork) -like 'minduel-empty-build-*') {
        Remove-Item -LiteralPath $resolvedWork -Recurse -Force -ErrorAction SilentlyContinue
    }
}
