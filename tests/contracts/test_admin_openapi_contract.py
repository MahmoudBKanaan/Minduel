from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
CONTRACT = ROOT / "contracts" / "openapi" / "minduel-admin-v1.yaml"


def api():
    return yaml.safe_load(CONTRACT.read_text(encoding="utf-8"))


def operations(document):
    for path, item in document["paths"].items():
        for method, operation in item.items():
            if method in {"get", "post", "put", "patch", "delete"}:
                yield path, method, operation


def test_admin_contract_is_separate_versioned_and_uses_admin_origin():
    document = api()
    assert document["openapi"] == "3.1.1"
    assert document["info"]["version"] == "1.0.0"
    assert document["servers"] == [{"url": "https://admin.minduel.local/admin/v1"}]
    assert document["components"]["securitySchemes"]["AdminBearer"]["bearerFormat"] == "opaque-admin-session"


def test_admin_contract_covers_every_required_local_workflow():
    required = {
        "Authentication", "Content", "Moderation", "Privacy", "Support",
        "Configuration", "Operations", "Audit", "AccessReview", "ReleaseEvidence",
    }
    actual = {tag for _, _, operation in operations(api()) for tag in operation["tags"]}
    assert required <= actual


def test_every_protected_admin_operation_declares_roles_and_high_risk_step_up():
    document = api()
    high_risk = 0
    for path, method, operation in operations(document):
        if operation.get("security") == []:
            assert path == "/auth/local"
            continue
        assert operation.get("x-admin-roles"), f"{method.upper()} {path} lacks server roles"
        if operation.get("x-step-up-required"):
            high_risk += 1
    assert high_risk >= 8


def test_participant_contract_does_not_contain_admin_paths():
    participant = yaml.safe_load(
        (ROOT / "contracts" / "openapi" / "minduel-v1.yaml").read_text(encoding="utf-8")
    )
    assert all(not path.startswith("/admin") for path in participant["paths"])


def test_content_and_moderation_workflow_operations_are_contractually_complete():
    operation_ids = {operation["operationId"] for _, _, operation in operations(api())}
    assert {
        "createCompetitionDraft", "createQuestionDraft",
        "updateCompetitionLocalization", "updateCompetitionVector",
        "updateQuestionLocalization", "updateQuestionAffinityTarget",
        "updateQuestionSourceAndLicense", "submitContentForReview",
        "approveContentVersion", "activateContentVersion",
        "suspendContentVersion", "retireContentVersion", "diffContentVersions",
        "listModerationReportQueue", "openModerationCase", "getModerationCase",
        "addModerationEvidenceMetadata", "addModerationFinding",
        "createModerationAction", "issueModerationSanction",
        "linkModerationCase", "listModerationAppeals", "decideModerationAppeal",
    } <= operation_ids


def test_privileged_content_and_moderation_operations_require_declared_purpose():
    document = api()
    for path, method, operation in operations(document):
        if not path.startswith(("/content/", "/moderation/")):
            continue
        parameters = operation.get("parameters", [])
        assert {"$ref": "#/components/parameters/AdminPurpose"} in parameters, (
            f"{method.upper()} {path} lacks the mandatory administrator purpose"
        )


def test_high_risk_role_separation_is_explicit():
    document = api()
    assert document["paths"]["/content/{kind}/{resourceId}/approve"]["post"]["x-admin-roles"] == [
        "CONTENT_REVIEWER"
    ]
    assert document["paths"]["/moderation/cases/{resourceId}/sanctions"]["post"]["x-admin-roles"] == [
        "TRUST_SAFETY_LEAD"
    ]
    assert document["paths"]["/moderation/appeals/{resourceId}/decision"]["post"]["x-admin-roles"] == [
        "TRUST_SAFETY_LEAD"
    ]


def test_privacy_support_and_configuration_workflows_are_complete_and_purpose_limited():
    document = api()
    operation_ids = {operation["operationId"] for _, _, operation in operations(document)}
    assert {
        "listPrivacyRequests", "getPrivacyRequest", "updatePrivacyIdentityVerification",
        "startPrivacyRequestProcessing", "createPrivacyProcessorStep", "updatePrivacyProcessorStep",
        "createPrivacyRequestException", "resolvePrivacyRequestException", "completePrivacyRequest",
        "listPrivacyLegalHolds", "createPrivacyLegalHold", "reviewPrivacyLegalHold", "releasePrivacyLegalHold",
        "getSupportAccountProjection", "listSupportSafeSessions", "getSupportSafeTechnicalProjection",
        "revokeParticipantSessions", "listRuntimeConfiguration", "putRuntimeConfiguration",
        "listFeatureFlags", "putFeatureFlag", "listKillSwitches", "putKillSwitch",
    } <= operation_ids
    for path, method, operation in operations(document):
        if path.startswith(("/privacy/", "/support/", "/configuration/")):
            assert {"$ref": "#/components/parameters/AdminPurpose"} in operation.get("parameters", []), (
                f"{method.upper()} {path} lacks the mandatory administrator purpose"
            )


def test_operations_audit_and_release_evidence_contract_matches_authoritative_views():
    document = api()
    operation_ids = {operation["operationId"] for _, _, operation in operations(document)}
    assert {
        "getOperationsStatus", "getOperationsHealth", "getQueueSummary", "getMediaSummary",
        "getRetentionJobStatus", "listAuditEvents", "exportAuditEvents",
        "listReleaseEvidence", "getReleaseEvidence", "submitReleaseEvidence",
    } <= operation_ids
    for path, method, operation in operations(document):
        if path.startswith(("/operations/", "/audit/", "/release-evidence")):
            assert {"$ref": "#/components/parameters/AdminPurpose"} in operation.get("parameters", []), (
                f"{method.upper()} {path} lacks the mandatory administrator purpose"
            )


def test_audit_export_is_bounded_and_formula_safe_semantics_are_documented():
    document = api()
    search = document["paths"]["/audit/events"]["get"]
    export = document["paths"]["/audit/events/export"]["get"]
    assert {parameter.get("$ref") for parameter in search["parameters"] if "$ref" in parameter} >= {
        "#/components/parameters/AuditFrom", "#/components/parameters/AuditTo"
    }
    response = export["responses"]["200"]
    assert "formula injection" in response["description"]
    assert "text/csv" in response["content"]


def test_spa_runtime_contract_exposes_authoritative_session_permissions_and_screen_queries():
    document = api()
    operation_ids = {operation["operationId"] for _, _, operation in operations(document)}
    assert {
        "getCurrentAdministrator", "listCompetitionVersions", "listQuestionVersions",
        "listAssessmentPacks", "listContentReviewQueue", "getAuditEvent",
    } <= operation_ids
    context = document["components"]["schemas"]["AdminSessionContext"]
    assert context["required"] == ["session", "permissions"]
    assert document["paths"]["/auth/me"]["get"]["x-admin-roles"]
