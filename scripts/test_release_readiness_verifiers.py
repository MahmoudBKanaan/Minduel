import importlib.util
import json
from datetime import datetime, timezone
from pathlib import Path

import yaml


HERE = Path(__file__).parent
ROOT = HERE.parent


def load(filename: str):
    spec = importlib.util.spec_from_file_location(filename.replace("-", "_"), HERE / filename)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader
    spec.loader.exec_module(module)
    return module


RETENTION = load("verify-retention-jobs.py")
RBAC = load("verify-rbac-matrix.py")
RELEASE = load("verify-release-config.py")
FRESHNESS = load("verify-evidence-freshness.py")


def test_retention_requires_enabled_job_test_metric_alert_and_exception_policy(tmp_path: Path):
    for name in ("Job.java", "JobTest.java", "Alert.yaml"):
        (tmp_path / name).write_text("evidence", encoding="utf-8")
    manifest = tmp_path / "retention.yaml"
    category = {
        "id": "session", "enabled": True, "job": "Job.java", "test": "JobTest.java",
        "metric": "minduel.retention.session", "alert": "Alert.yaml",
        "exception_behaviour": {"policy": "legal-hold-only", "approved_by": "PrivacyLegal"},
    }
    manifest.write_text(yaml.safe_dump({"categories": [category]}), encoding="utf-8")
    assert RETENTION.verify(tmp_path, manifest) == []
    category["enabled"] = False
    category["exception_behaviour"] = None
    manifest.write_text(yaml.safe_dump({"categories": [category]}), encoding="utf-8")
    errors = RETENTION.verify(tmp_path, manifest)
    assert any("disabled" in error for error in errors)
    assert any("unapproved" in error for error in errors)


def test_rbac_requires_explicit_allow_or_deny_test_for_every_role(tmp_path: Path):
    test = tmp_path / "AuthorizationTest.java"
    test.write_text("allow and deny cases", encoding="utf-8")
    openapi = tmp_path / "openapi.yaml"
    openapi.write_text(
        yaml.safe_dump({"paths": {"/profile": {"get": {"operationId": "GetProfile"}}}}),
        encoding="utf-8",
    )
    matrix = tmp_path / "matrix.yaml"
    row = {
        "operation_id": "GetProfile",
        "roles": {
            role: {"decision": decision, "test": "AuthorizationTest.java"}
            for role, decision in (("PARTICIPANT", "ALLOW"), ("MODERATOR", "DENY"))
        },
    }
    matrix.write_text(
        yaml.safe_dump({"roles": ["PARTICIPANT", "MODERATOR"], "endpoints": [row]}),
        encoding="utf-8",
    )
    assert RBAC.verify(tmp_path, matrix, openapi) == []
    del row["roles"]["MODERATOR"]
    matrix.write_text(yaml.safe_dump({"roles": ["PARTICIPANT", "MODERATOR"], "endpoints": [row]}), encoding="utf-8")
    assert any("GetProfile/MODERATOR" in error for error in RBAC.verify(tmp_path, matrix, openapi))


def test_release_config_rejects_debug_local_cleartext_defaults_region_and_disabled_controls():
    schema = json.loads((ROOT / "config/application-config.schema.json").read_text(encoding="utf-8"))
    values, parse_errors = RELEASE.CONFIG.read_environment(ROOT / "config/environments/production.env.template")
    assert parse_errors == []
    unsafe = dict(values)
    unsafe.update({
        "MINDUEL_REGION": "us-central1",
        "MINDUEL_SERVER_HOST": "localhost",
        "MINDUEL_FEATURE_REPORT_ENABLED": "false",
        "MINDUEL_MEDIA_RECORDING_ENABLED": "true",
        "OTEL_EXPORTER_OTLP_ENDPOINT": "http://localhost:4317",
    })
    errors = RELEASE.verify(unsafe, schema, ROOT / "production.env.template", {"me-central2"})
    assert any("unapproved production region" in error for error in errors)
    assert any("local endpoint" in error or "production host" in error for error in errors)
    assert any("cleartext endpoint" in error for error in errors)
    assert any("mandatory production control disabled" in error for error in errors)
    assert any("prohibited production control enabled" in error for error in errors)


def test_evidence_freshness_requires_all_types_files_and_valid_windows(tmp_path: Path):
    now = datetime(2026, 7, 26, tzinfo=timezone.utc)
    entries = []
    for evidence_id in sorted(FRESHNESS.REQUIRED):
        path = f"{evidence_id}.json"
        (tmp_path / path).write_text("{}", encoding="utf-8")
        entries.append({
            "id": evidence_id, "path": path, "generated_at": "2026-07-25T00:00:00Z",
            "expires_at": "2026-08-01T00:00:00Z", "maximum_age_days": 30,
        })
    policy = tmp_path / "freshness.yaml"
    policy.write_text(yaml.safe_dump({"evidence": entries}), encoding="utf-8")
    assert FRESHNESS.verify(tmp_path, policy, now) == []
    entries[0]["expires_at"] = "2026-07-25T00:00:00Z"
    policy.write_text(yaml.safe_dump({"evidence": entries}), encoding="utf-8")
    assert any("expired" in error for error in FRESHNESS.verify(tmp_path, policy, now))
