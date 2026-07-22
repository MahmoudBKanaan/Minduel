from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8"))


def test_logout_is_authenticated_owned_and_idempotent() -> None:
    operation = API["paths"]["/auth/logout"]["post"]
    assert operation["operationId"] == "Logout"
    assert operation["x-full-path"] == "/v1/auth/logout"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert "#/components/parameters/IdempotencyKey" in {
        parameter["$ref"] for parameter in operation["parameters"]
    }
    request = API["components"]["schemas"]["LogoutRequest"]
    assert request["properties"]["sessionId"]["format"] == "uuid"
    response = API["components"]["schemas"]["LogoutResponse"]
    assert response["required"] == ["loggedOut"]
    assert response["properties"]["loggedOut"]["type"] == "boolean"
