from pathlib import Path

import yaml


ROOT = Path(__file__).parents[2]


def test_media_grant_contract_is_owned_idempotent_and_e2ee_scoped():
    api = yaml.safe_load((ROOT / "contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
    operation = api["paths"]["/battles/{battleId}/media-grant"]["post"]
    assert operation["operationId"] == "GetMediaGrant"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert {"$ref": "#/components/parameters/IdempotencyKey"} in operation["parameters"]
    request = api["components"]["schemas"]["GetMediaGrantRequest"]
    assert set(request["required"]) == {"participantSessionId", "clientProtocolVersion", "e2eePublicKey"}
    response = api["components"]["schemas"]["GetMediaGrantResponse"]
    assert set(response["required"]) == {
        "serverUrl", "roomName", "participantToken", "expiresAt", "e2eeEnvelope", "iceServers"
    }


def test_media_grant_boundary_records_are_generated_without_jpa_entities():
    root = ROOT / "backend/battle/src/main/java/com/minduel/battle/api/model"
    for name in ("GetMediaGrantRequest.java", "GetMediaGrantResponse.java"):
        source = (root / name).read_text(encoding="utf-8")
        assert "@Generated" in source
        assert "jakarta.persistence" not in source
        assert "@Entity" not in source


def test_media_grant_clients_are_generated_and_drift_registered():
    kotlin = ROOT / "android/core-network/src/main/kotlin/com/minduel/api/generated/GetMediaGrantApi.kt"
    typescript = ROOT / "admin-web/src/api/generated/getMediaGrant.ts"
    drift = (ROOT / "tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert kotlin.exists() and typescript.exists()
    assert "GetMediaGrantApi.kt" in drift and "getMediaGrant.ts" in drift
