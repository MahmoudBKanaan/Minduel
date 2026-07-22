$ErrorActionPreference = 'Stop'
$module = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
terraform "-chdir=$module" fmt -check -recursive
terraform "-chdir=$module" init -backend=false -input=false
terraform "-chdir=$module" validate
tflint "--chdir=$module" --init
tflint "--chdir=$module" --recursive
checkov -d $module --config-file (Join-Path $module 'tests/.checkov.yaml')
opa test (Join-Path $module 'tests/policy')
terraform "-chdir=$module" test
