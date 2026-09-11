# PostgreSQL failover runbook

**Owner:** Database incident commander  
**RPO:** 15 minutes or better  
**RTO:** 2 hours  
**Evidence:** `build/evidence/dr/<INCIDENT_ID>/`

This runbook is executable only with an active incident, two-person approval, an isolated restore
project and the production change-control record. Never delete or overwrite the failed primary
during diagnosis.

## 1. Detect and contain

```bash
export INCIDENT_ID=INC-000000
export PROD_PROJECT_ID=minduel-production-000
export INSTANCE=minduel-production-postgres
mkdir -p "build/evidence/dr/${INCIDENT_ID}"
gcloud sql instances describe "${INSTANCE}" --project="${PROD_PROJECT_ID}" --format=json \
  > "build/evidence/dr/${INCIDENT_ID}/detection.json"
```

Page the Incident Commander, Database Lead, Security and Privacy/Legal. Stop new battle and queue
admission. Preserve existing sessions only while their latest battle sequence is durable.

## 2. Decision authority

The Incident Commander proposes failover. The Database Lead verifies replica/restore-point health,
the Privacy owner confirms tombstone handling, and Release Authority supplies the second approval.
Record identities, UTC time, selected recovery point, expected data loss and rollback boundary.

```bash
test -f "build/evidence/dr/${INCIDENT_ID}/approvals.yaml"
grep -q 'decision: APPROVE' "build/evidence/dr/${INCIDENT_ID}/approvals.yaml"
```

## 3. Promote or restore

Prefer managed regional HA promotion. If the HA path is unavailable, create the isolated restore
environment and restore the selected backup/PITR point:

```bash
infrastructure/backup/create_restore_environment.sh
infrastructure/backup/restore_postgres.sh
```

Do not make the restored service routable. Run `DeletionTombstoneReplayJob` through the restricted
maintenance worker and write `DELETION_TOMBSTONES_REPLAYED` only after every active tombstone reports
a verified deletion state.

## 4. Validate integrity

```bash
python infrastructure/backup/post_restore_verify.py \
  --database-url "${RESTORE_DATABASE_URL}" \
  --restore-evidence-dir "${RESTORE_EVIDENCE_DIR}" \
  --row-count-baseline config/backup/row-count-baseline.json \
  --expected-schema-version "${EXPECTED_SCHEMA_VERSION}" \
  --report "${RESTORE_EVIDENCE_DIR}/post-restore-report.json"
test -f "${RESTORE_EVIDENCE_DIR}/POST_RESTORE_VERIFIED"
```

Review schema version, row counts, all foreign keys, unique battle results/experience, consent
history, moderation audit and deletion tombstones. A single violation aborts connection switching.

## 5. Switch connections

Rotate the database endpoint secret to the verified target, deploy the same signed application
digest, and canary one instance. Verify readiness, error rate, queue admission, WebSocket replay and
one synthetic battle before gradual promotion. Record old/new instance identifiers and secret
versions. Never copy credentials into the evidence directory.

## 6. Roll back

If integrity, readiness or battle checks fail, remove the canary from service, restore the previous
endpoint secret version and keep admission paused. Do not reverse-write from the candidate database.
Escalate any suspected data loss or privacy breach. Preserve both database instances and all
evidence until Incident Command and Privacy/Legal approve disposal.

## 7. Close

Record achieved RPO/RTO, affected interval, tombstones replayed, invariant results, customer impact,
cost and corrective actions. Schedule a restore rehearsal and retrospective; keep the Reliability
and Operations release gates blocked until evidence is approved.
