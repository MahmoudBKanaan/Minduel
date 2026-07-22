from pathlib import Path
import yaml

ROOT=Path(__file__).parents[2]

def test_export_status_contract_is_owned_and_download_is_ready_only():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 operation=api["paths"]["/privacy/export"]["get"]
 assert operation["operationId"]=="GetExportStatus" and operation["security"]==[{"participantOAuth2":["participant"]}]
 request_id=next(parameter for parameter in operation["parameters"] if parameter.get("name")=="requestId")
 assert request_id["required"] is False and request_id["schema"]["format"]=="uuid"
 response=api["components"]["schemas"]["GetExportStatusResponse"]
 assert "READY" in response["properties"]["status"]["enum"]
 assert response["properties"]["downloadUrl"]["type"]=="string"
 assert response["allOf"][0]["then"]["required"]==["downloadUrl"]
 assert response["allOf"][0]["else"]["not"]["required"]==["downloadUrl"]

def test_export_status_boundaries_are_generated_without_jpa():
 root=ROOT/"backend/privacy/src/main/java/com/minduel/privacy/api/model"
 for name in ("GetExportStatusRequest.java","GetExportStatusResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_export_status_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/GetExportStatusApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/getExportStatus.ts").exists()
 assert "GetExportStatusApi.kt" in drift and "getExportStatus.ts" in drift

def test_request_export_is_recently_authenticated_and_idempotent():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 operation=api["paths"]["/privacy/export"]["post"]
 assert operation["operationId"]=="RequestExport"
 assert {"$ref":"#/components/parameters/IdempotencyKey"} in operation["parameters"]
 request=api["components"]["schemas"]["RequestExportRequest"]
 assert request["properties"]["format"]["enum"]==["JSON_ZIP"]
 assert request["properties"]["recentAuthenticationToken"]["writeOnly"] is True

def test_request_export_boundaries_are_generated_without_jpa():
 root=ROOT/"backend/privacy/src/main/java/com/minduel/privacy/api/model"
 for name in ("RequestExportRequest.java","RequestExportResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_request_export_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/RequestExportApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/requestExport.ts").exists()
 assert "RequestExportApi.kt" in drift and "requestExport.ts" in drift

def test_deletion_request_requires_recent_authentication_and_exact_confirmation():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 operation=api["paths"]["/privacy/deletion"]["post"]
 assert operation["operationId"]=="RequestDeletion"
 assert {"$ref":"#/components/parameters/IdempotencyKey"} in operation["parameters"]
 request=api["components"]["schemas"]["RequestDeletionRequest"]
 assert request["properties"]["confirmationText"]["const"]=="DELETE MY ACCOUNT"
 assert request["properties"]["recentAuthenticationToken"]["writeOnly"] is True

def test_deletion_boundaries_are_generated_without_jpa():
 root=ROOT/"backend/privacy/src/main/java/com/minduel/privacy/api/model"
 for name in ("RequestDeletionRequest.java","RequestDeletionResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_deletion_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/RequestDeletionApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/requestDeletion.ts").exists()
 assert "RequestDeletionApi.kt" in drift and "requestDeletion.ts" in drift

def test_deletion_status_has_no_request_fields_and_completion_is_conditional():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 operation=api["paths"]["/privacy/deletion"]["get"]
 assert operation["operationId"]=="GetDeletionStatus"
 assert operation["parameters"]==[{"$ref":"#/components/parameters/ClientCorrelationId"}]
 response=api["components"]["schemas"]["GetDeletionStatusResponse"]
 assert response["allOf"][0]["then"]["required"]==["requestId","completedAt"]
 assert response["allOf"][0]["else"]["not"]["required"]==["completedAt"]

def test_deletion_status_boundaries_are_generated_without_jpa():
 root=ROOT/"backend/privacy/src/main/java/com/minduel/privacy/api/model"
 for name in ("GetDeletionStatusRequest.java","GetDeletionStatusResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_deletion_status_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/GetDeletionStatusApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/getDeletionStatus.ts").exists()
 assert "GetDeletionStatusApi.kt" in drift and "getDeletionStatus.ts" in drift
