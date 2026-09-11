from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
API = yaml.safe_load((ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8"))


def test_get_assessment_is_authenticated_and_language_scoped() -> None:
    operation = API["paths"]["/assessment/current"]["get"]
    assert operation["operationId"] == "GetAssessment"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    language = next(item for item in operation["parameters"] if item.get("name") == "language")
    assert language["in"] == "query" and language["required"] is True
    assert language["schema"] == {"$ref": "#/components/schemas/Language"}


def test_assessment_contract_contains_exact_binary_content_shape_without_weights() -> None:
    response = API["components"]["schemas"]["GetAssessmentResponse"]
    assert set(response["required"]) == {"assessmentVersionId", "totalItems", "progress", "items"}
    assert response["properties"]["totalItems"] == {"type": "integer", "const": 128}
    item = API["components"]["schemas"]["AssessmentItem"]
    assert set(item["required"]) == {"id", "order", "wording", "optionA", "optionB", "dimensionId", "savedAnswer", "contentLanguage"}
    assert set(item["properties"]) == {"id", "order", "wording", "optionA", "optionB", "dimensionId", "savedAnswer", "contentLanguage"}
    serialized = str(response).lower() + str(item).lower()
    assert "weight" not in serialized
    assert "reversekey" not in serialized


def test_assessment_boundary_models_are_generated_and_not_persistence_entities() -> None:
    model_root = (
        ROOT
        / "backend"
        / "assessment"
        / "src"
        / "main"
        / "java"
        / "com"
        / "minduel"
        / "assessment"
        / "api"
        / "model"
    )
    for name in (
        "GetAssessmentRequest.java",
        "GetAssessmentResponse.java",
        "SaveAssessmentResponseRequest.java",
        "SaveAssessmentResponseResponse.java",
        "CompleteAssessmentRequest.java",
        "CompleteAssessmentResponse.java",
    ):
        text = (model_root / name).read_text(encoding="utf-8")
        assert "@Generated" in text
        assert "jakarta.persistence" not in text
        assert "javax.persistence" not in text
        assert "weight" not in text.lower()


def test_get_assessment_generated_clients_are_registered_for_drift_detection() -> None:
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "GetAssessmentApi.kt" in drift
    assert "getAssessment.ts" in drift


def test_save_assessment_response_is_owned_idempotent_binary_autosave() -> None:
    operation = API["paths"]["/assessment/responses/{itemId}"]["put"]
    assert operation["operationId"] == "SaveAssessmentResponse"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert {"$ref": "#/components/parameters/IdempotencyKey"} in operation["parameters"]
    item_id = next(item for item in operation["parameters"] if item.get("name") == "itemId")
    assert item_id["schema"]["format"] == "uuid"
    request = API["components"]["schemas"]["SaveAssessmentResponseRequest"]
    assert set(request["required"]) == {"assessmentVersionId", "answer", "clientRevision"}
    assert request["properties"]["answer"]["enum"] == [-1, 1]
    assert request["properties"]["clientRevision"]["minimum"] == 0


def test_saved_response_returns_authoritative_revision_and_progress() -> None:
    response = API["components"]["schemas"]["SaveAssessmentResponseResponse"]
    assert set(response["required"]) == {"itemId", "answer", "savedAt", "serverRevision", "progress"}
    assert response["properties"]["answer"]["enum"] == [-1, 1]
    assert response["properties"]["serverRevision"]["minimum"] == 0


def test_save_assessment_generated_clients_are_registered_for_drift_detection() -> None:
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "SaveAssessmentResponseApi.kt" in drift
    assert "saveAssessmentResponse.ts" in drift


def test_complete_assessment_is_idempotent_versioned_and_non_diagnostic() -> None:
    operation = API["paths"]["/assessment/complete"]["post"]
    assert operation["operationId"] == "CompleteAssessment"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    assert {"$ref": "#/components/parameters/IdempotencyKey"} in operation["parameters"]
    request = API["components"]["schemas"]["CompleteAssessmentRequest"]
    assert set(request["required"]) == {"assessmentVersionId", "expectedRevision"}
    assert request["properties"]["expectedRevision"]["minimum"] == 0
    response = API["components"]["schemas"]["CompleteAssessmentResponse"]
    assert set(response["required"]) == {
        "vectorVersionId",
        "qualityState",
        "completedAt",
        "matchingEligible",
    }
    assert response["properties"]["qualityState"]["enum"] == [
        "VALID",
        "REVIEW_REQUIRED",
        "RETAKE_REQUIRED",
    ]
    assert "diagnos" not in str(response).lower()


def test_complete_assessment_generated_clients_are_registered_for_drift_detection() -> None:
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "CompleteAssessmentApi.kt" in drift
    assert "completeAssessment.ts" in drift


def test_affinity_summary_is_localized_owned_and_excludes_vector_values() -> None:
    operation = API["paths"]["/affinity/summary"]["get"]
    assert operation["operationId"] == "GetAffinitySummary"
    assert operation["security"] == [{"participantOAuth2": ["participant"]}]
    language = next(item for item in operation["parameters"] if item.get("name") == "language")
    assert language["schema"] == {"$ref": "#/components/schemas/Language"}
    response = API["components"]["schemas"]["GetAffinitySummaryResponse"]
    assert set(response["required"]) == {
        "vectorVersionId",
        "summarySections",
        "confidenceBand",
        "qualityNotice",
        "matchingUse",
        "retakeAllowedAt",
    }
    serialized = str(response).lower()
    assert "dimension" not in serialized
    assert "vectorvalues" not in serialized
    assert "diagnos" not in serialized


def test_affinity_summary_models_and_generated_clients_are_safe_boundaries() -> None:
    model_root = (
        ROOT
        / "backend"
        / "assessment"
        / "src"
        / "main"
        / "java"
        / "com"
        / "minduel"
        / "assessment"
        / "api"
        / "model"
    )
    for name in ("GetAffinitySummaryRequest.java", "GetAffinitySummaryResponse.java"):
        text = (model_root / name).read_text(encoding="utf-8")
        assert "@Generated" in text
        assert "jakarta.persistence" not in text
        assert "javax.persistence" not in text
        assert "dimension" not in text.lower()
    drift = (ROOT / "tools" / "contracts" / "check_generated_client_drift.mjs").read_text(encoding="utf-8")
    assert "GetAffinitySummaryApi.kt" in drift
    assert "getAffinitySummary.ts" in drift
