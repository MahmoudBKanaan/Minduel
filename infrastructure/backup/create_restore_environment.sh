#!/usr/bin/env bash
set -euo pipefail

: "${RESTORE_PROJECT_ID:?required}"
: "${RESTORE_TFVARS:?required}"
: "${RESTORE_EVIDENCE_DIR:?required}"

case "${RESTORE_PROJECT_ID}" in
  *restore*|*recovery*) ;;
  *) echo "restore project id must identify an isolated restore/recovery project" >&2; exit 2 ;;
esac
case "${RESTORE_PROJECT_ID}" in *prod*|*production*) echo "production target forbidden" >&2; exit 2 ;; esac
test -f "${RESTORE_TFVARS}"

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
terraform_root="${repo_root}/infrastructure/terraform/modules/backups"
test -d "${terraform_root}" || {
  echo "isolated restore Terraform module is absent: ${terraform_root}" >&2
  exit 2
}
mkdir -p "${RESTORE_EVIDENCE_DIR}"

terraform -chdir="${terraform_root}" init -input=false -lockfile=readonly
terraform -chdir="${terraform_root}" plan -input=false -lock=true \
  -var-file="${RESTORE_TFVARS}" -out="${RESTORE_EVIDENCE_DIR}/restore.tfplan"
terraform -chdir="${terraform_root}" show -json \
  "${RESTORE_EVIDENCE_DIR}/restore.tfplan" > "${RESTORE_EVIDENCE_DIR}/restore-plan.json"

# The restore project must have no default network and no public ingress before apply.
jq -e '
  [.resource_changes[]? |
    select(.type == "google_compute_network" and .change.after.auto_create_subnetworks == true)] |
  length == 0
' "${RESTORE_EVIDENCE_DIR}/restore-plan.json" >/dev/null
jq -e '
  [.resource_changes[]? |
    select(.type == "google_compute_firewall") |
    .change.after.source_ranges[]? |
    select(. == "0.0.0.0/0" or . == "::/0")] |
  length == 0
' "${RESTORE_EVIDENCE_DIR}/restore-plan.json" >/dev/null

terraform -chdir="${terraform_root}" apply -input=false -auto-approve \
  "${RESTORE_EVIDENCE_DIR}/restore.tfplan"
terraform -chdir="${terraform_root}" output -json > "${RESTORE_EVIDENCE_DIR}/restore-outputs.json"
touch "${RESTORE_EVIDENCE_DIR}/NETWORK_ACCESS_DISABLED"
