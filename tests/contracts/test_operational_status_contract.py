from pathlib import Path
import yaml
ROOT=Path(__file__).parents[2]

def test_operational_status_is_public_and_protocol_scoped():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 operation=api["paths"]["/status"]["get"]
 assert operation["operationId"]=="GetOperationalStatus" and operation["security"]==[]
 protocol=next(parameter for parameter in operation["parameters"] if parameter.get("name")=="clientProtocolVersion")
 assert protocol["required"] is True and protocol["schema"]["maxLength"]==64

def test_operational_status_has_stable_safe_fields():
 api=yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
 response=api["components"]["schemas"]["GetOperationalStatusResponse"]
 assert set(response["required"])=={"maintenanceMode","degradedFeatures","minimumProtocolVersion","serverTime","messageKey"}
 assert response["properties"]["degradedFeatures"]["uniqueItems"] is True

def test_operational_status_boundaries_are_generated_without_jpa():
 root=ROOT/"backend/application/src/main/java/com/minduel/application/api/model"
 for name in ("GetOperationalStatusRequest.java","GetOperationalStatusResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_operational_status_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/GetOperationalStatusApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/getOperationalStatus.ts").exists()
 assert "GetOperationalStatusApi.kt" in drift and "getOperationalStatus.ts" in drift
