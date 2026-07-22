from pathlib import Path

import yaml


ROOT = Path(__file__).parents[2]


def test_battle_snapshot_is_participant_specific_and_has_sequence_cursor():
    api = yaml.safe_load((ROOT / "contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
    operation = api["paths"]["/battles/{battleId}/snapshot"]["get"]
    assert operation["operationId"] == "GetBattleSnapshot"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    after = next(parameter for parameter in operation["parameters"] if parameter.get("name") == "afterSequence")
    assert after["required"] is False and after["schema"]["minimum"] == 0


def test_snapshot_exposes_safe_opponent_and_no_live_strike_property():
    api = yaml.safe_load((ROOT / "contracts/openapi/minduel-v1.yaml").read_text(encoding="utf-8"))
    schemas = api["components"]["schemas"]
    assert set(schemas["SafeBattleOpponent"]["properties"]) == {
        "participantId", "alias", "avatarId", "ready", "connected"
    }
    snapshot_properties = schemas["GetBattleSnapshotResponse"]["properties"]
    assert not any("strike" in name.lower() for name in snapshot_properties)


def test_snapshot_boundary_records_are_generated_without_jpa_entities():
    root = ROOT / "backend/battle/src/main/java/com/minduel/battle/api/model"
    for name in ("GetBattleSnapshotRequest.java", "GetBattleSnapshotResponse.java"):
        source = (root / name).read_text(encoding="utf-8")
        assert "@Generated" in source and "jakarta.persistence" not in source and "@Entity" not in source


def test_snapshot_clients_are_generated_and_drift_registered():
    kotlin = ROOT / "android/core-network/src/main/kotlin/com/minduel/api/generated/GetBattleSnapshotApi.kt"
    typescript = ROOT / "admin-web/src/api/generated/getBattleSnapshot.ts"
    drift = (ROOT / "tools/contracts/check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert kotlin.exists() and typescript.exists()
    assert "GetBattleSnapshotApi.kt" in drift and "getBattleSnapshot.ts" in drift
