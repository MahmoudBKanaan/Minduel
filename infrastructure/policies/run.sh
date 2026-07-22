#!/usr/bin/env sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
opa test "$ROOT"
if [ "$#" -eq 1 ]; then
  opa eval --fail --input "$1" --data "$ROOT" 'count(data.minduel.infrastructure.terraform.deny) == 0'
fi
