$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
foreach ($environment in @('dev', 'staging', 'production')) {
  $directory = Join-Path $root $environment
  terraform "-chdir=$directory" fmt -check -recursive
  terraform "-chdir=$directory" init -backend=false -input=false
  terraform "-chdir=$directory" validate
  tflint "--chdir=$directory" --init
  tflint "--chdir=$directory" --recursive
  terraform "-chdir=$directory" test
}
checkov -d $root --config-file (Join-Path $PSScriptRoot '.checkov.yaml')
opa test (Join-Path $PSScriptRoot 'policy')
