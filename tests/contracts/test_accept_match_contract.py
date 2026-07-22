from pathlib import Path

import yaml


ROOT = Path(__file__).parents[2]


def test_accept_match_contract_is_strict_and_secured():
    contract = yaml.safe_load((ROOT / "contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
    operation = contract["paths"]["/matches/{matchId}/accept"]["post"]
    assert operation["operationId"] == "AcceptMatch"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert any(parameter.get("name") == "matchId" and parameter["schema"]["format"] == "uuid"
               for parameter in operation["parameters"])
    request = contract["components"]["schemas"]["AcceptMatchRequest"]
    assert request["additionalProperties"] is False
    assert request["properties"]["decision"]["enum"] == ["ACCEPT", "DECLINE"]
    assert request["properties"]["expectedLeaseVersion"]["minimum"] == 0
    response = contract["components"]["schemas"]["AcceptMatchResponse"]
    assert response["properties"]["battleId"]["type"] == ["string", "null"]


def test_accept_match_boundary_records_do_not_expose_persistence_types():
    model_dir = ROOT / "backend/matchmaking/src/main/java/com/minduel/matchmaking/api/model"
    for name in ("AcceptMatchRequest.java", "AcceptMatchResponse.java"):
        source = (model_dir / name).read_text(encoding="utf-8")
        assert "jakarta.persistence" not in source
        assert "@Entity" not in source


def test_accept_match_clients_are_generated_and_drift_registered():
    kotlin = ROOT / "android/core-network/src/main/kotlin/com/minduel/api/generated/AcceptMatchApi.kt"
    typescript = ROOT / "admin-web/src/api/generated/acceptMatch.ts"
    drift = (ROOT / "tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert kotlin.exists() and typescript.exists()
    assert "AcceptMatchApi.kt" in drift and "acceptMatch.ts" in drift
