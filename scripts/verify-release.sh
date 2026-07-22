#!/usr/bin/env sh
set -eu
if [ "$#" -eq 1 ] && [ "$1" = "--help" ]; then
  SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
  exec python "$SCRIPT_DIR/run.py" verify-release --help
fi
if [ "$#" -ne 1 ]; then
  echo "usage: verify-release.sh <releaseId>" >&2
  exit 2
fi
SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
exec python "$SCRIPT_DIR/run.py" verify-release "$1"
