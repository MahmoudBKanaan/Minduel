param(
    [Parameter(Mandatory = $true)][string]$LintImage,
    [Parameter(Mandatory = $true)][string]$GeneratorImage,
    [Parameter(Mandatory = $true)][string]$CompatibilityImage
)

$ErrorActionPreference = "Stop"
foreach ($image in @($LintImage, $GeneratorImage, $CompatibilityImage)) {
    if ($image -notmatch '@sha256:[0-9a-f]{64}$') {
        throw "Every OpenAPI tool image must be pinned by immutable sha256 digest: $image"
    }
}

$repository = (Resolve-Path (Join-Path $PSScriptRoot "../..")).Path
$contract = "/workspace/contracts/openapi/minduel-v1.yaml"
$baseline = "/workspace/contracts/openapi/baseline/minduel-v1.yaml"
$generated = Join-Path $repository "build/generated/openapi"
New-Item -ItemType Directory -Force -Path $generated | Out-Null

docker run --rm --network none -v "${repository}:/workspace:ro" $LintImage lint $contract
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

docker run --rm --network none -v "${repository}:/workspace:ro" $GeneratorImage validate -i $contract
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

foreach ($generator in @("spring", "kotlin", "typescript-fetch")) {
    $destination = Join-Path $generated $generator
    New-Item -ItemType Directory -Force -Path $destination | Out-Null
    docker run --rm --network none -v "${repository}:/workspace:ro" -v "${destination}:/output" `
        $GeneratorImage generate -i $contract -g $generator -o /output --skip-validate-spec
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

docker run --rm --network none -v "${repository}:/workspace:ro" $CompatibilityImage breaking $baseline $contract
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

node (Join-Path $PSScriptRoot "check_generated_client_drift.mjs")
exit $LASTEXITCODE
