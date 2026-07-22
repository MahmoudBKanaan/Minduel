#!/usr/bin/env sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
for ENVIRONMENT in dev staging production; do
  DIRECTORY="$ROOT/$ENVIRONMENT"
  terraform -chdir="$DIRECTORY" fmt -check -recursive
  terraform -chdir="$DIRECTORY" init -backend=false -input=false
  terraform -chdir="$DIRECTORY" validate
  tflint --chdir="$DIRECTORY" --init
  tflint --chdir="$DIRECTORY" --recursive
  terraform -chdir="$DIRECTORY" test
done
checkov -d "$ROOT" --config-file "$ROOT/tests/.checkov.yaml"
opa test "$ROOT/tests/policy"
