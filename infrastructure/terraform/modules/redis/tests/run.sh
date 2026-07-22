#!/usr/bin/env sh
set -eu
MODULE=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
terraform -chdir="$MODULE" fmt -check -recursive
terraform -chdir="$MODULE" init -backend=false -input=false
terraform -chdir="$MODULE" validate
tflint --chdir="$MODULE" --init
tflint --chdir="$MODULE" --recursive
checkov -d "$MODULE" --config-file "$MODULE/tests/.checkov.yaml"
opa test "$MODULE/tests/policy"
terraform -chdir="$MODULE" test
