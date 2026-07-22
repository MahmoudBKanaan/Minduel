#!/usr/bin/env sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/../infrastructure/terraform" && pwd)
RUNNERS=$(find "$ROOT" -type f -name run.sh | sort)
if [ -z "$RUNNERS" ]; then echo "No Terraform test runners found" >&2; exit 1; fi
printf '%s\n' "$RUNNERS" | while IFS= read -r runner; do
  echo "Terraform CI: $runner"
  "$runner"
done
