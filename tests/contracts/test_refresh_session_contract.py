from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8"))


def test_refresh_session_contract_rotates_bounded_tokens() -> None:
    operation = API["paths"]["/auth/refresh"]["post"]
    assert operation["operationId"] == "RefreshSession"
    assert operation["x-full-path"] == "/v1/auth/refresh"
    assert operation["security"] == []
    assert "#/components/parameters/IdempotencyKey" in {
        parameter["$ref"] for parameter in operation["parameters"]
    }
    request = API["components"]["schemas"]["RefreshSessionRequest"]
    assert request["properties"]["refreshToken"]["maxLength"] == 4096
    assert request["properties"]["deviceId"]["format"] == "uuid"
    response = API["components"]["schemas"]["RefreshSessionResponse"]
    assert set(response["required"]) == {
        "accessToken", "accessTokenExpiresAt", "refreshToken", "sessionId"
    }
