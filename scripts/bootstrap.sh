#!/usr/bin/env sh
set -eu
SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
if command -v python3 >/dev/null 2>&1; then
  exec python3 "$SCRIPT_DIR/bootstrap.py" "$@"
fi
echo "ERROR: Python 3 is required to run the toolchain preflight. Install Python 3.13.14." >&2
exit 1
