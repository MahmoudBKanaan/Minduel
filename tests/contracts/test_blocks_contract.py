from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8"))


def test_create_block_is_authenticated_and_idempotent() -> None:
    operation = API["paths"]["/blocks"]["post"]
    assert operation["operationId"] == "CreateBlock"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert {"$ref": "#/components/parameters/IdempotencyKey"} in operation["parameters"]


def test_create_block_contract_uses_authorised_context_and_immediate_active_result() -> None:
    request = API["components"]["schemas"]["CreateBlockRequest"]
    assert set(request["required"]) == {"targetParticipantId", "contextType", "contextId"}
    assert request["properties"]["contextType"]["enum"] == ["BATTLE", "REPORT", "HISTORY"]
    response = API["components"]["schemas"]["CreateBlockResponse"]
    assert set(response["required"]) == {"blockId", "createdAt", "active"}
    assert response["properties"]["active"]["const"] is True


def test_create_block_boundary_models_and_generated_clients() -> None:
    model_root = (
        ROOT
        / "backend"
        / "profile"
        / "src"
        / "main"
        / "java"
        / "com"
        / "minduel"
        / "profile"
        / "api"
        / "model"
    )
    for name in ("CreateBlockRequest.java", "CreateBlockResponse.java"):
        text = (model_root / name).read_text(encoding="utf-8")
        assert "@Generated" in text
        assert "jakarta.persistence" not in text
        assert "javax.persistence" not in text
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "CreateBlockApi.kt" in drift
    assert "createBlock.ts" in drift


def test_delete_block_uses_owned_uuid_path_and_idempotent_result() -> None:
    operation = API["paths"]["/blocks/{blockId}"]["delete"]
    assert operation["operationId"] == "DeleteBlock"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert {"$ref": "#/components/parameters/IdempotencyKey"} in operation["parameters"]
    block_id = next(item for item in operation["parameters"] if item.get("name") == "blockId")
    assert block_id["in"] == "path" and block_id["required"] is True
    assert block_id["schema"]["format"] == "uuid"
    response = API["components"]["schemas"]["DeleteBlockResponse"]
    assert response["required"] == ["removed"]


def test_delete_block_models_are_generated_and_not_persistence_entities() -> None:
    model_root = (
        ROOT
        / "backend"
        / "profile"
        / "src"
        / "main"
        / "java"
        / "com"
        / "minduel"
        / "profile"
        / "api"
        / "model"
    )
    for name in ("DeleteBlockRequest.java", "DeleteBlockResponse.java"):
        text = (model_root / name).read_text(encoding="utf-8")
        assert "@Generated" in text
        assert "jakarta.persistence" not in text
        assert "javax.persistence" not in text


def test_delete_block_generated_clients_are_registered_for_drift_detection() -> None:
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "DeleteBlockApi.kt" in drift
    assert "deleteBlock.ts" in drift
