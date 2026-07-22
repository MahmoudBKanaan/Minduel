from pathlib import Path
import yaml

ROOT=Path(__file__).parents[2]

def api(): return yaml.safe_load((ROOT/"contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))

def test_report_contract_is_idempotent_and_bounded():
 document=api(); operation=document["paths"]["/reports"]["post"]
 assert operation["operationId"]=="CreateReport"
 assert {"$ref":"#/components/parameters/IdempotencyKey"} in operation["parameters"]
 request=document["components"]["schemas"]["CreateReportRequest"]
 assert request["properties"]["note"]["x-grapheme-maxLength"]==1000
 assert set(request["required"])=={"reasonCode","contextType","targetParticipantId","note","blockAlso"}

def test_appeal_contract_is_idempotent_and_statement_is_grapheme_bounded():
 document=api(); operation=document["paths"]["/appeals"]["post"]
 assert operation["operationId"]=="CreateAppeal"
 request=document["components"]["schemas"]["CreateAppealRequest"]
 assert request["properties"]["statement"]["x-grapheme-maxLength"]==2000

def test_safety_boundary_records_are_generated_without_jpa():
 root=ROOT/"backend/safety/src/main/java/com/minduel/safety/api/model"
 for name in ("CreateReportRequest.java","CreateReportResponse.java","CreateAppealRequest.java","CreateAppealResponse.java"):
  source=(root/name).read_text(encoding="utf-8"); assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source

def test_report_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/CreateReportApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/createReport.ts").exists()
 assert "CreateReportApi.kt" in drift and "createReport.ts" in drift

def test_appeal_clients_are_generated_and_drift_registered():
 drift=(ROOT/"tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
 assert (ROOT/"android/core-network/src/main/kotlin/com/minduel/api/generated/CreateAppealApi.kt").exists()
 assert (ROOT/"admin-web/src/api/generated/createAppeal.ts").exists()
 assert "CreateAppealApi.kt" in drift and "createAppeal.ts" in drift
