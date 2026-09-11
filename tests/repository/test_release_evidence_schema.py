import json
from pathlib import Path

import pytest
from jsonschema import Draft202012Validator, FormatChecker
from jsonschema.exceptions import ValidationError


ROOT = Path(__file__).resolve().parents[2]
SCHEMA = json.loads((ROOT / "release/evidence/schema.json").read_text(encoding="utf-8"))
VALIDATOR = Draft202012Validator(SCHEMA, format_checker=FormatChecker())
SHA256 = "sha256:" + ("a" * 64)


def valid_manifest() -> dict:
    artifact = {"path": "build/evidence/report.json", "sha256": SHA256}
    gate = {"outcome": "PASS", "artifacts": [artifact]}
    return {
        "schemaVersion": "1.0",
        "releaseId": "release-2026.07.26",
        "gitTag": "v1.0.0",
        "commit": "a" * 40,
        "androidAabDigest": SHA256,
        "containerDigests": {"backend": SHA256, "admin-web": SHA256},
        "sboms": [artifact],
        "provenance": [artifact],
        "migrations": gate,
        "tests": gate,
        "scans": gate,
        "performance": gate,
        "disasterRecovery": gate,
        "approvals": [
            {
                "role": "ReleaseManager",
                "approver": "release-owner",
                "decision": "APPROVE",
                "decidedAt": "2026-07-26T12:00:00Z",
            }
        ],
        "deployments": [
            {
                "environment": "staging",
                "deploymentId": "deploy-123",
                "region": "me-central2",
                "artifactDigests": [SHA256],
            }
        ],
    }


def test_schema_accepts_complete_release_evidence():
    VALIDATOR.validate(valid_manifest())


@pytest.mark.parametrize(
    "field",
    [
        "releaseId",
        "gitTag",
        "commit",
        "androidAabDigest",
        "containerDigests",
        "sboms",
        "provenance",
        "migrations",
        "tests",
        "scans",
        "performance",
        "disasterRecovery",
        "approvals",
        "deployments",
    ],
)
def test_schema_rejects_every_missing_required_evidence_class(field: str):
    manifest = valid_manifest()
    del manifest[field]
    with pytest.raises(ValidationError):
        VALIDATOR.validate(manifest)


def test_schema_rejects_unknown_fields_and_unpinned_digests():
    manifest = valid_manifest()
    manifest["undeclaredEvidence"] = {}
    with pytest.raises(ValidationError):
        VALIDATOR.validate(manifest)

    manifest = valid_manifest()
    manifest["containerDigests"]["backend"] = "latest"
    with pytest.raises(ValidationError):
        VALIDATOR.validate(manifest)
