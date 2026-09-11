param(
    [string]$AndroidRoot = (Join-Path $PSScriptRoot '..\android')
)

$ErrorActionPreference = 'Stop'
$android = (Resolve-Path -LiteralPath $AndroidRoot).Path
$sourceRoot = Join-Path $android 'artwork-source\originals'
$ffmpeg = (Get-Command ffmpeg -ErrorAction Stop).Source
$heroRelativePaths = @(
    'feature-auth\src\main\res\drawable-nodpi\auth_hero.webp',
    'feature-consent\src\main\res\drawable-nodpi\consent_hero.webp',
    'feature-onboarding\src\main\res\drawable-nodpi\onboarding_hero.webp',
    'feature-assessment\src\main\res\drawable-nodpi\assessment_intro_hero.webp',
    'feature-assessment\src\main\res\drawable-nodpi\assessment_results_hero.webp',
    'feature-discovery\src\main\res\drawable-nodpi\competition_hero.webp',
    'feature-battle\src\main\res\drawable-nodpi\battle_reconnect_hero.webp',
    'feature-matchmaking\src\main\res\drawable-nodpi\match_search_hero.webp',
    'feature-startup\src\main\res\drawable-nodpi\startup_hero.webp'
)
$densityWidths = [ordered]@{ mdpi = 480; hdpi = 720; xhdpi = 960; xxhdpi = 1440; xxxhdpi = 1920 }
$renderedAssetBudgets = @{
    'feature-auth\src\main\res\drawable-nodpi\auth_credential.webp' = 128
    'feature-auth\src\main\res\drawable-nodpi\auth_user.webp' = 128
    'feature-auth\src\main\res\drawable-nodpi\auth_password.webp' = 128
    'feature-auth\src\main\res\drawable-nodpi\auth_protection.webp' = 128
    'feature-auth\src\main\res\drawable-nodpi\auth_google.webp' = 512
    'feature-auth\src\main\res\drawable-nodpi\auth_meta.webp' = 512
    'feature-auth\src\main\res\drawable-nodpi\auth_passkey.webp' = 512
}

function Assert-WithinAndroid([string]$Path) {
    $full = [System.IO.Path]::GetFullPath($Path)
    if (-not $full.StartsWith($android, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Asset path escapes Android root: $full"
    }
}

function Convert-Webp([string]$InputPath, [string]$OutputPath, [int]$MaximumEdge) {
    Assert-WithinAndroid $OutputPath
    $directory = Split-Path -Parent $OutputPath
    New-Item -ItemType Directory -Force -Path $directory | Out-Null
    & $ffmpeg -hide_banner -loglevel error -y -i $InputPath -vf "scale='if(gt(iw,ih),min(iw,$MaximumEdge),-2)':'if(gt(iw,ih),-2,min(ih,$MaximumEdge))'" -c:v libwebp -quality 84 -compression_level 3 $OutputPath
    if ($LASTEXITCODE -ne 0) { throw "ffmpeg failed for $InputPath" }
}

foreach ($relative in $heroRelativePaths) {
    $runtime = Join-Path $android $relative
    $source = Join-Path $sourceRoot $relative
    Assert-WithinAndroid $runtime
    if (Test-Path -LiteralPath $runtime) {
        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $source) | Out-Null
        if (-not (Test-Path -LiteralPath $source)) { Copy-Item -LiteralPath $runtime -Destination $source }
    }
    if (-not (Test-Path -LiteralPath $source)) { throw "Missing source artwork: $source" }
    $moduleRoot = $relative.Substring(0, $relative.IndexOf('\src\main\res\'))
    $name = Split-Path -Leaf $relative
    foreach ($entry in $densityWidths.GetEnumerator()) {
        $output = Join-Path $android "$moduleRoot\src\main\res\drawable-$($entry.Key)\$name"
        Convert-Webp $source $output $entry.Value
    }
    if ($name -eq 'auth_hero.webp') {
        # Common 420-dpi mid-range devices render the 480dp auth page at about 1080 physical px.
        Convert-Webp $source (Join-Path $android "$moduleRoot\src\main\res\drawable-420dpi\$name") 1080
    }
    if (Test-Path -LiteralPath $runtime) { Remove-Item -LiteralPath $runtime }
}

$runtimeWebps = Get-ChildItem -LiteralPath $android -Recurse -File -Filter *.webp |
    Where-Object {
        $_.FullName -like '*\src\main\res\drawable-*\*' -and
            $_.FullName -notlike '*\build\*' -and
            $_.FullName -notlike "$sourceRoot*"
    }
foreach ($asset in $runtimeWebps) {
    $relative = $asset.FullName.Substring($android.Length + 1)
    $probe = & ffprobe -v error -select_streams v:0 -show_entries stream=width,height -of csv=s=x:p=0 -- $asset.FullName
    if ($probe -notmatch '^(\d+)x(\d+)$') { continue }
    $width = [int]$matches[1]
    $height = [int]$matches[2]
    $renderedBudget = $renderedAssetBudgets[$relative]
    $maximumEdge = if ($renderedBudget) {
        if ([Math]::Max($width, $height) -le $renderedBudget) { continue }
        $renderedBudget
    } elseif ($asset.DirectoryName -like '*\drawable-nodpi') {
        if ([Math]::Max($width, $height) -le 1440) { continue }
        1024
    } else {
        if ([int64]$width * [int64]$height * 4 -le 12MB) { continue }
        1600
    }
    $source = Join-Path $sourceRoot $relative
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $source) | Out-Null
    if (-not (Test-Path -LiteralPath $source)) { Copy-Item -LiteralPath $asset.FullName -Destination $source }
    Convert-Webp $source $asset.FullName $maximumEdge
}

$python = (Get-Command python -ErrorAction SilentlyContinue)?.Source
if (-not $python) { $python = (Get-Command py -ErrorAction Stop).Source }
& $python (Join-Path $PSScriptRoot 'verify_android_raster_assets.py') $android
if ($LASTEXITCODE -ne 0) { throw 'Optimized assets did not pass the raster budget.' }
