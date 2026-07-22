from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8"))


def test_get_profile_is_an_authenticated_owned_read() -> None:
    operation = API["paths"]["/profile"]["get"]
    assert operation["operationId"] == "GetProfile"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert operation["parameters"] == [{"$ref": "#/components/parameters/ClientCorrelationId"}]


def test_get_profile_contains_privacy_separated_controls() -> None:
    profile = API["components"]["schemas"]["GetProfileResponse"]
    expected = {
        "alias",
        "avatarId",
        "optionalFields",
        "visibilitySettings",
        "matchingSettings",
        "language",
        "contentBoundaries",
    }
    assert set(profile["required"]) == expected
    assert set(profile["properties"]) == expected
    assert profile["properties"]["visibilitySettings"] != profile["properties"]["matchingSettings"]


def test_profile_boundary_models_are_generated_and_not_persistence_entities() -> None:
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
    for name in (
        "GetProfileRequest.java",
        "GetProfileResponse.java",
        "PatchProfileRequest.java",
        "PatchProfileResponse.java",
    ):
        text = (model_root / name).read_text(encoding="utf-8")
        assert "@Generated" in text
        assert "jakarta.persistence" not in text
        assert "javax.persistence" not in text


def test_get_profile_generated_clients_are_registered_for_drift_detection() -> None:
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "GetProfileApi.kt" in drift
    assert "getProfile.ts" in drift


def test_patch_profile_is_explicit_authenticated_and_idempotent() -> None:
    operation = API["paths"]["/profile"]["patch"]
    assert operation["operationId"] == "PatchProfile"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert {"$ref": "#/components/parameters/IdempotencyKey"} in operation["parameters"]
    request = API["components"]["schemas"]["PatchProfileRequest"]
    assert request["additionalProperties"] is False
    assert request["minProperties"] == 1
    assert set(request["properties"]) == {
        "alias",
        "avatarId",
        "bio",
        "countryBand",
        "educationBand",
        "interests",
        "visibility",
        "matchingUse",
        "contentBoundaries",
    }


def test_patch_profile_response_contains_updated_profile_and_version() -> None:
    response = API["components"]["schemas"]["PatchProfileResponse"]
    assert "version" in response["required"]
    assert response["properties"]["version"] == {"type": "integer", "format": "int64", "minimum": 1}


def test_patch_profile_generated_clients_are_registered_for_drift_detection() -> None:
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "PatchProfileApi.kt" in drift
    assert "patchProfile.ts" in drift
