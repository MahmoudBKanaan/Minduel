#!/usr/bin/env bash
set -euo pipefail

: "${RESTORE_PROJECT_ID:?required}"
: "${RESTORE_INSTANCE:?required}"
: "${SOURCE_INSTANCE:?required}"
: "${RESTORE_EVIDENCE_DIR:?required}"
: "${EXPECTED_DUMP_SHA256:?required}"

case "${RESTORE_PROJECT_ID}" in *restore*|*recovery*) ;; *) echo "isolated restore project required" >&2; exit 2 ;; esac
case "${RESTORE_PROJECT_ID}:${RESTORE_INSTANCE}" in *prod*|*production*) echo "production restore target forbidden" >&2; exit 2 ;; esac
test -f "${RESTORE_EVIDENCE_DIR}/NETWORK_ACCESS_DISABLED"

if [[ -n "${BACKUP_ID:-}" && -n "${PITR_TIMESTAMP:-}" ]]; then
  echo "select either BACKUP_ID or PITR_TIMESTAMP, not both" >&2
  exit 2
elif [[ -n "${BACKUP_ID:-}" ]]; then
  [[ "${BACKUP_ID}" =~ ^[0-9]+$ ]]
  gcloud sql backups restore "${BACKUP_ID}" --quiet \
    --project="${RESTORE_PROJECT_ID}" --restore-instance="${RESTORE_INSTANCE}"
elif [[ -n "${PITR_TIMESTAMP:-}" ]]; then
  [[ "${PITR_TIMESTAMP}" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}T.*Z$ ]]
  gcloud sql instances clone "${SOURCE_INSTANCE}" "${RESTORE_INSTANCE}" --quiet \
    --project="${RESTORE_PROJECT_ID}" --point-in-time="${PITR_TIMESTAMP}"
else
  echo "BACKUP_ID or PITR_TIMESTAMP is required" >&2
  exit 2
fi

gcloud sql instances describe "${RESTORE_INSTANCE}" --project="${RESTORE_PROJECT_ID}" \
  --format=json > "${RESTORE_EVIDENCE_DIR}/restored-instance.json"
jq -e '.settings.ipConfiguration.ipv4Enabled == false' \
  "${RESTORE_EVIDENCE_DIR}/restored-instance.json" >/dev/null

: "${RESTORE_DATABASE_URL:?restricted restore database URL required}"
dump="${RESTORE_EVIDENCE_DIR}/restored-database.dump"
pg_dump --format=custom --no-owner --no-privileges --dbname="${RESTORE_DATABASE_URL}" --file="${dump}"
printf '%s  %s\n' "${EXPECTED_DUMP_SHA256}" "${dump}" | sha256sum --check -
touch "${RESTORE_EVIDENCE_DIR}/DATABASE_RESTORED_CHECKSUM_VALID"
# Network access remains disabled until tombstone replay and post_restore_verify.py pass.
