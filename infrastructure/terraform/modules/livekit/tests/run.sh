#!/usr/bin/env sh
set -eu
M=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
terraform -chdir="$M" fmt -check -recursive
terraform -chdir="$M" init -backend=false -input=false
terraform -chdir="$M" validate
tflint --chdir="$M" --init
tflint --chdir="$M" --recursive
checkov -d "$M" --config-file "$M/tests/.checkov.yaml"
opa test "$M/tests/policy"
terraform -chdir="$M" test
