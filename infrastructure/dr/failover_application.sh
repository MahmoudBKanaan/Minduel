#!/usr/bin/env bash
set -euo pipefail

: "${INCIDENT_ID:?required}"
: "${GCP_PROJECT_ID:?required}"
: "${REGION:?required}"
: "${SOURCE_MIG:?required}"
: "${REPLACEMENT_TEMPLATE:?required}"
: "${DATABASE_URL:?required}"
: "${DRAIN_TIMEOUT_SECONDS:=900}"

case "${GCP_PROJECT_ID}" in *prod*|*production*) : ;; *) echo "controlled production project required" >&2; exit 2 ;; esac
[[ "${INCIDENT_ID}" =~ ^INC-[0-9]{6,}$ ]]
[[ "${DRAIN_TIMEOUT_SECONDS}" =~ ^[0-9]+$ ]]

evidence_dir="${EVIDENCE_DIR:-build/evidence/dr/${INCIDENT_ID}}"
mkdir -p "${evidence_dir}"
printf '%s\n' "${INCIDENT_ID}" > "${evidence_dir}/incident-id"

# Stop new assignments before replacing any instance.
psql "${DATABASE_URL}" --no-psqlrc --set ON_ERROR_STOP=1 --command \
  "UPDATE minduel.application_instance SET state='DRAINING', draining_at=clock_timestamp()
   WHERE state='RUNNING';"

deadline=$((SECONDS + DRAIN_TIMEOUT_SECONDS))
while (( SECONDS < deadline )); do
  undurable="$(psql "${DATABASE_URL}" --no-psqlrc -At --set ON_ERROR_STOP=1 --command \
    "SELECT count(*) FROM minduel.battle b
      WHERE b.state IN ('LOBBY','ACTIVE','SCORING')
        AND b.sequence > 0
        AND NOT EXISTS (
          SELECT 1 FROM minduel.battle_state_event e
          WHERE e.battle_id=b.id AND e.sequence=b.sequence
        );")"
  [[ "${undurable}" == "0" ]] && break
  sleep 5
done
[[ "${undurable:-1}" == "0" ]] || { echo "active battle state is not durable; replacement aborted" >&2; exit 1; }

gcloud compute instance-groups managed set-instance-template "${SOURCE_MIG}" \
  --project="${GCP_PROJECT_ID}" --region="${REGION}" --template="${REPLACEMENT_TEMPLATE}"
gcloud compute instance-groups managed rolling-action replace "${SOURCE_MIG}" \
  --project="${GCP_PROJECT_ID}" --region="${REGION}" \
  --max-unavailable=1 --min-ready=60
gcloud compute instance-groups managed wait-until "${SOURCE_MIG}" \
  --project="${GCP_PROJECT_ID}" --region="${REGION}" --stable --timeout=1800

gcloud compute instance-groups managed describe "${SOURCE_MIG}" \
  --project="${GCP_PROJECT_ID}" --region="${REGION}" --format=json \
  > "${evidence_dir}/replacement-mig.json"
touch "${evidence_dir}/APPLICATION_FAILOVER_COMPLETED"
