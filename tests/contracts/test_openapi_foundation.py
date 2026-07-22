from pathlib import Path
import re

import yaml


ROOT = Path(__file__).resolve().parents[2]
CONTRACT_PATH = ROOT / "contracts" / "openapi" / "minduel-v1.yaml"
REQUIRED_SCHEMAS = {
    "UuidV7",
    "Language",
    "Rfc3339Timestamp",
    "Cursor",
    "IdempotencyKey",
    "CorrelationId",
    "Problem",
    "PageInfo",
    "Alias",
    "PublicParticipant",
    "ConsentDecision",
}
PROBLEM_FIELDS = {
    "type",
    "title",
    "status",
    "code",
    "detail",
    "correlationId",
    "retryable",
    "retryAfterSeconds",
    "currentState",
    "currentVersion",
    "fieldErrors",
}


def contract() -> dict:
    return yaml.safe_load(CONTRACT_PATH.read_text(encoding="utf-8"))


def test_uses_required_openapi_json_schema_version_and_base_path() -> None:
    api = contract()
    assert api["openapi"] == "3.1.1"
    assert api["jsonSchemaDialect"] == "https://json-schema.org/draft/2020-12/schema"
    assert api["servers"] == [{"url": "/v1", "description": "Version 1 base path"}]
    assert api["x-minduel-json-encoding"] == "UTF-8"


def test_reusable_schemas_and_core_constraints_are_present() -> None:
    schemas = contract()["components"]["schemas"]
    assert REQUIRED_SCHEMAS <= set(schemas)
    assert schemas["Language"]["enum"] == ["en", "ar"]
    assert schemas["Rfc3339Timestamp"]["format"] == "date-time"
    assert re.fullmatch(schemas["UuidV7"]["pattern"], schemas["UuidV7"]["examples"][0])
    assert schemas["PublicParticipant"]["additionalProperties"] is False
    assert "private account identifiers" in schemas["PublicParticipant"]["description"]


def test_every_response_contract_requires_a_correlation_id() -> None:
    api = contract()
    policy = api["x-correlation-policy"]
    assert policy["requestHeader"] == "X-Correlation-Id"
    assert policy["clientValueRequired"] is False
    assert policy["generateWhenAbsent"] is True
    assert policy["responseHeaderRequired"] is True
    request_header = api["components"]["parameters"]["ClientCorrelationId"]
    assert request_header["required"] is False
    assert request_header["schema"]["$ref"].endswith("/CorrelationId")
    assert api["components"]["headers"]["CorrelationId"]["required"] is True
    for path in api["paths"].values():
        for operation in path.values():
            if not isinstance(operation, dict) or "responses" not in operation:
                continue
            for response in operation["responses"].values():
                if "$ref" in response:
                    response = api["components"]["responses"][response["$ref"].rsplit("/", 1)[1]]
                assert "X-Correlation-Id" in response["headers"]


def test_retryable_mutations_require_idempotency_and_24_hour_retention() -> None:
    api = contract()
    policy = api["x-idempotency-policy"]
    assert policy["requiredFor"] == ["POST", "PUT", "PATCH"]
    assert policy["defaultRetention"] == "PT24H"
    assert policy["longerDomainRetentionAllowed"] is True
    parameter = api["components"]["parameters"]["IdempotencyKey"]
    assert parameter["name"] == "Idempotency-Key"
    assert parameter["required"] is True
    for path in api["paths"].values():
        for method in ("post", "put", "patch"):
            operation = path.get(method)
            if operation and operation.get("x-retryable") is True:
                references = {item.get("$ref") for item in operation.get("parameters", [])}
                assert "#/components/parameters/IdempotencyKey" in references


def test_participant_oauth_and_administration_oidc_cookie_are_defined() -> None:
    api = contract()
    schemes = api["components"]["securitySchemes"]
    assert schemes["participantOAuth2"]["type"] == "oauth2"
    assert "authorizationCode" in schemes["participantOAuth2"]["flows"]
    assert schemes["adminOidc"]["type"] == "openIdConnect"
    cookie = schemes["adminSessionCookie"]
    assert cookie["type"] == "apiKey" and cookie["in"] == "cookie"
    assert cookie["name"].startswith("__Host-")
    assert cookie["x-cookie-attributes"] == {
        "Secure": True,
        "HttpOnly": True,
        "SameSite": "Strict",
        "Path": "/",
        "Domain": None,
    }


def test_problem_response_is_safe_complete_and_problem_json() -> None:
    api = contract()
    problem = api["components"]["schemas"]["Problem"]
    assert set(problem["properties"]) == PROBLEM_FIELDS
    assert problem["additionalProperties"] is False
    assert {"type", "title", "status", "code", "correlationId", "retryable"} <= set(
        problem["required"]
    )
    assert problem["x-sensitive-details-prohibited"]
    response = api["components"]["responses"]["Problem"]
    media = response["content"]["application/problem+json"]
    assert media["schema"]["$ref"] == "#/components/schemas/Problem"
    assert media["x-character-encoding"] == "UTF-8"
