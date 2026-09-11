#!/usr/bin/env bash
# Thin wrapper: on Windows run ensure-docker.ps1 via PowerShell.
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if command -v pwsh >/dev/null 2>&1; then
  exec pwsh -NoProfile -File "$SCRIPT_DIR/ensure-docker.ps1" "$@"
elif command -v powershell.exe >/dev/null 2>&1; then
  exec powershell.exe -NoProfile -File "$SCRIPT_DIR/ensure-docker.ps1" "$@"
else
  echo "ensure-docker: run scripts/ensure-docker.ps1 on Windows hosts" >&2
  exit 1
fi
