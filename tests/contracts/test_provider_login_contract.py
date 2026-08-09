from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8"))


def test_provider_login_operation_and_schemas_match_required_contract() -> None:
    operation = API["paths"]["/auth/provider"]["post"]
    assert operation["operationId"] == "ProviderLogin"
    assert operation["x-full-path"] == "/v1/auth/provider"
    assert operation["security"] == []
    references = {parameter["$ref"] for parameter in operation["parameters"]}
    assert "#/components/parameters/IdempotencyKey" in references
    request = API["components"]["schemas"]["ProviderLoginRequest"]
    assert request["properties"]["provider"]["enum"] == ["GOOGLE", "PASSKEY", "LOCAL"]
    guard = (ROOT / "backend/application/src/main/java/com/minduel/config/LocalOnlySecurityGuard.java").read_text(
        encoding="utf-8"
    )
    assert "local-provider-enabled" in guard
    assert request["properties"]["assertion"]["maxLength"] == 16384
    assert request["properties"]["nonce"]["maxLength"] == 256
    assert request["properties"]["deviceId"]["format"] == "uuid"
    assert request["properties"]["deviceName"]["maxLength"] == 100
    response = API["components"]["schemas"]["ProviderLoginResponse"]
    assert set(response["required"]) == set(response["properties"])


def test_magic_link_operation_is_non_enumerating_and_bounded() -> None:
    operation = API["paths"]["/auth/magic-link"]["post"]
    assert operation["operationId"] == "MagicLinkRequest"
    assert operation["x-full-path"] == "/v1/auth/magic-link"
    request = API["components"]["schemas"]["MagicLinkRequestRequest"]["properties"]
    assert request["email"]["minLength"] == 3 and request["email"]["maxLength"] == 254
    assert request["redirectNonce"]["maxLength"] == 256
    response = API["components"]["schemas"]["MagicLinkRequestResponse"]["properties"]
    assert response["accepted"]["type"] == "boolean"
    assert response["cooldownSeconds"]["minimum"] == 0


def test_generated_boundaries_contain_no_persistence_types() -> None:
    java_models = ROOT / "backend" / "identity" / "src" / "main" / "java" / "com" / "minduel" / "identity" / "api" / "model"
    for model in (
        "ProviderLoginRequest.java",
        "ProviderLoginResponse.java",
        "MagicLinkRequestRequest.java",
        "MagicLinkRequestResponse.java",
        "MagicLinkRedeemRequest.java",
        "MagicLinkRedeemResponse.java",
        "RefreshSessionRequest.java",
        "RefreshSessionResponse.java",
        "LogoutRequest.java",
        "LogoutResponse.java",
        "ListSessionsRequest.java",
        "ListSessionsResponse.java",
        "DeleteSessionRequest.java",
        "DeleteSessionResponse.java",
    ):
        text = (java_models / model).read_text(encoding="utf-8")
        assert "@Generated" in text
        assert "jakarta.persistence" not in text
        assert "javax.persistence" not in text
