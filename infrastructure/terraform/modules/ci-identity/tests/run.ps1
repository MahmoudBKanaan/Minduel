$ErrorActionPreference = 'Stop'
$m = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
terraform "-chdir=$m" fmt -check -recursive
terraform "-chdir=$m" init -backend=false -input=false
terraform "-chdir=$m" validate
tflint "--chdir=$m" --init
tflint "--chdir=$m" --recursive
checkov -d $m --config-file (Join-Path $m 'tests/.checkov.yaml')
opa test (Join-Path $m 'tests/policy')
terraform "-chdir=$m" test
