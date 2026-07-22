from pathlib import Path
import yaml
ROOT=Path(__file__).resolve().parents[2]; API=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
def test_random_queue_is_idempotent_and_safety_scoped():
 op=API["paths"]["/queues/random"]["post"]; assert op["operationId"]=="JoinRandomQueue"; assert {"$ref":"#/components/parameters/IdempotencyKey"} in op["parameters"]
 request=API["components"]["schemas"]["JoinRandomQueueRequest"]; assert set(request["required"])=={"language","protocolVersion","contentBoundaries","microphoneReady","networkClass"}
def test_competition_queue_is_exact_version_scoped():
 op=API["paths"]["/queues/competition"]["post"]; assert op["operationId"]=="JoinCompetitionQueue"
 request=API["components"]["schemas"]["JoinCompetitionQueueRequest"]; assert "competitionVersionId" in request["required"]
def test_queue_models_are_generated_without_persistence():
 root=ROOT/"backend/matchmaking/src/main/java/com/minduel/matchmaking/api/model"
 for name in ("JoinRandomQueueRequest.java","JoinRandomQueueResponse.java","JoinCompetitionQueueRequest.java","JoinCompetitionQueueResponse.java"):
  text=(root/name).read_text(encoding="utf-8"); assert "@Generated" in text and "persistence" not in text
def test_cancel_queue_is_owned_and_idempotent():
 op=API["paths"]["/queues/current"]["delete"]; assert op["operationId"]=="CancelQueue"; assert {"$ref":"#/components/parameters/IdempotencyKey"} in op["parameters"]
 response=API["components"]["schemas"]["CancelQueueResponse"]; assert set(response["required"])=={"cancelled","cooldownUntil"}
def test_cancel_queue_clients_are_generated_and_drift_registered():
 kotlin=ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/CancelQueueApi.kt"
 typescript=ROOT/"admin-web/src/api/generated/cancelQueue.ts"
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert kotlin.exists() and typescript.exists()
 assert "CancelQueueApi.kt" in drift and "cancelQueue.ts" in drift
