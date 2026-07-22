from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8"))


def test_list_sessions_has_safe_owned_session_shape() -> None:
    operation = API["paths"]["/sessions"]["get"]
    assert operation["operationId"] == "ListSessions"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    response = API["components"]["schemas"]["ListSessionsResponse"]
    assert response["required"] == ["sessions"]
    summary = API["components"]["schemas"]["SessionSummary"]
    assert set(summary["required"]) == set(summary["properties"])
    assert summary["properties"]["riskState"]["enum"] == ["NORMAL", "ELEVATED", "HIGH"]


def test_delete_session_uses_uuid_path_and_terminated_result() -> None:
    operation = API["paths"]["/sessions/{sessionId}"]["delete"]
    assert operation["operationId"] == "DeleteSession"
    session_id = next(item for item in operation["parameters"] if item.get("name") == "sessionId")
    assert session_id["in"] == "path" and session_id["required"] is True
    assert session_id["schema"]["format"] == "uuid"
    assert {"$ref": "#/components/parameters/IdempotencyKey"} in operation["parameters"]
    response = API["components"]["schemas"]["DeleteSessionResponse"]
    assert response["required"] == ["terminated"]
    assert response["properties"]["terminated"]["type"] == "boolean"
