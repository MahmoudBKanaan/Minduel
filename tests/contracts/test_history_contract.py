from pathlib import Path

import yaml


ROOT = Path(__file__).parents[2]


def test_history_contract_has_bounded_cursor_pagination_and_language():
    api = yaml.safe_load((ROOT / "contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
    operation = api["paths"]["/history"]["get"]
    assert operation["operationId"] == "GetHistory"
    parameters = {parameter.get("name"): parameter for parameter in operation["parameters"] if "name" in parameter}
    assert parameters["limit"]["schema"]["maximum"] == 100
    assert parameters["language"]["required"] is True


def test_history_is_minimized_to_own_scores_and_permitted_alias():
    api = yaml.safe_load((ROOT / "contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
    properties = api["components"]["schemas"]["HistoryBattle"]["properties"]
    assert set(properties) == {
        "battleId", "competition", "date", "outcome", "rawOwnScore", "adjustedOwnScore", "opponentAlias"
    }
    assert not any("strike" in key.lower() or "opponentscore" in key.lower() for key in properties)


def test_history_boundary_records_are_generated_without_jpa_entities():
    root = ROOT / "backend/battle/src/main/java/com/minduel/battle/api/model"
    for name in ("GetHistoryRequest.java", "GetHistoryResponse.java"):
        source = (root / name).read_text(encoding="utf-8")
        assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source


def test_history_clients_are_generated_and_drift_registered():
    kotlin = ROOT / "android/core-network/src/main/kotlin/com/minduel/api/generated/GetHistoryApi.kt"
    typescript = ROOT / "admin-web/src/api/generated/getHistory.ts"
    drift = (ROOT / "tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert kotlin.exists() and typescript.exists() and "GetHistoryApi.kt" in drift and "getHistory.ts" in drift
