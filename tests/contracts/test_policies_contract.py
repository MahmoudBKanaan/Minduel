from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8"))


def test_list_policies_contract_is_authenticated_and_language_scoped() -> None:
    operation = API["paths"]["/policies"]["get"]
    assert operation["operationId"] == "ListPolicies"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    language = next(item for item in operation["parameters"] if item.get("name") == "language")
    assert language["in"] == "query" and language["required"] is True
    assert language["schema"] == {"$ref": "#/components/schemas/Language"}


def test_policy_response_has_every_required_versioned_field() -> None:
    response = API["components"]["schemas"]["ListPoliciesResponse"]
    assert response["required"] == ["policies"]
    policy = API["components"]["schemas"]["PolicyDocument"]
    expected = {"type", "version", "title", "body", "mandatory", "publishedAt", "hash"}
    assert set(policy["required"]) == expected
    assert set(policy["properties"]) == expected
    assert policy["properties"]["hash"]["pattern"] == "^[a-f0-9]{64}$"


def test_generated_policy_boundary_models_are_not_persistence_entities() -> None:
    model_root = (
        ROOT
        / "backend"
        / "consent"
        / "src"
        / "main"
        / "java"
        / "com"
        / "minduel"
        / "consent"
        / "api"
        / "model"
    )
    for name in (
        "ListPoliciesRequest.java",
        "ListPoliciesResponse.java",
        "RecordConsentRequest.java",
        "RecordConsentResponse.java",
    ):
        text = (model_root / name).read_text(encoding="utf-8")
        assert "@Generated" in text
        assert "jakarta.persistence" not in text
        assert "javax.persistence" not in text


def test_record_consent_is_authenticated_idempotent_and_versioned() -> None:
    operation = API["paths"]["/consents"]["post"]
    assert operation["operationId"] == "RecordConsent"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert {"$ref": "#/components/parameters/IdempotencyKey"} in operation["parameters"]
    request = API["components"]["schemas"]["RecordConsentRequest"]
    assert set(request["required"]) == {
        "consentType",
        "policyVersion",
        "decision",
        "language",
        "evidenceContext",
    }
    assert request["properties"]["decision"]["enum"] == ["ACCEPT", "WITHDRAW"]


def test_record_consent_response_contains_effective_decision() -> None:
    response = API["components"]["schemas"]["RecordConsentResponse"]
    assert set(response["required"]) == {"consentId", "consentType", "decision", "effectiveAt"}
    assert response["properties"]["consentId"]["format"] == "uuid"
    assert response["properties"]["decision"]["enum"] == ["ACCEPT", "WITHDRAW"]


def test_list_policies_generated_clients_are_registered_for_drift_detection() -> None:
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "ListPoliciesApi.kt" in drift
    assert "listPolicies.ts" in drift


def test_record_consent_generated_clients_are_registered_for_drift_detection() -> None:
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "RecordConsentApi.kt" in drift
    assert "recordConsent.ts" in drift
