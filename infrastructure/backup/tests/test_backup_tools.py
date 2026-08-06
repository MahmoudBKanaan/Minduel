from datetime import datetime, timedelta, timezone
import importlib.util
from pathlib import Path
import sys


ROOT = Path(__file__).resolve().parents[3]


def load(name: str):
    path = ROOT / "infrastructure" / "backup" / f"{name}.py"
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader is not None
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


def test_backup_verification_accepts_current_encrypted_restore_point():
    module = load("verify_backup")
    now = datetime(2026, 7, 26, 12, 0, tzinfo=timezone.utc)
    result = module.verify(
        {
            "id": "42",
            "status": "SUCCESSFUL",
            "endTime": (now - timedelta(minutes=5)).isoformat(),
            "sizeBytes": "1000",
            "kmsKeyName": "projects/example/cryptoKeys/backups",
            "encryptionStatus": "ENCRYPTED",
            "pointInTimeRecoveryEnabled": True,
            "transactionLogRetentionDays": 7,
        },
        now=now,
        max_age_seconds=900,
        previous_sizes=[950, 1000, 1050],
        anomaly_ratio=2.0,
    )
    assert result.passed
    assert "minduel_backup_verification_success 1" in module.prometheus(result)


def test_backup_verification_rejects_stale_unencrypted_or_anomalous_backup():
    module = load("verify_backup")
    now = datetime(2026, 7, 26, 12, 0, tzinfo=timezone.utc)
    result = module.verify(
        {
            "id": "42",
            "status": "SUCCESSFUL",
            "endTime": (now - timedelta(minutes=16)).isoformat(),
            "sizeBytes": "1",
            "pointInTimeRecoveryEnabled": False,
            "transactionLogRetentionDays": 0,
        },
        now=now,
        max_age_seconds=900,
        previous_sizes=[1000, 1100],
        anomaly_ratio=2.0,
    )
    assert not result.passed
    assert result.size_anomaly
    assert not result.restore_point_available


def test_restore_scripts_are_fail_closed_and_preserve_network_isolation():
    create = (ROOT / "infrastructure/backup/create_restore_environment.sh").read_text(encoding="utf-8")
    restore = (ROOT / "infrastructure/backup/restore_postgres.sh").read_text(encoding="utf-8")
    assert "0.0.0.0/0" in create and "NETWORK_ACCESS_DISABLED" in create
    assert "terraform" in create and "restore-plan.json" in create
    assert "production restore target forbidden" in restore
    assert "BACKUP_ID" in restore and "PITR_TIMESTAMP" in restore
    assert "sha256sum --check" in restore
    assert "POST_RESTORE_VERIFIED" not in restore


def test_post_restore_verifier_covers_every_required_integrity_class():
    source = (ROOT / "infrastructure/backup/post_restore_verify.py").read_text(encoding="utf-8")
    for control in (
        "schema_version",
        "row_counts",
        "foreign_keys",
        "result_integrity",
        "consent_history",
        "moderation_audit",
        "deletion_tombstones",
        "DELETION_TOMBSTONES_REPLAYED",
    ):
        assert control in source


def test_application_and_database_failover_require_drain_integrity_and_rollback():
    script = (ROOT / "infrastructure/dr/failover_application.sh").read_text(encoding="utf-8")
    runbook = (ROOT / "infrastructure/dr/failover_database.md").read_text(encoding="utf-8")
    assert "state='DRAINING'" in script
    assert "battle_state_event" in script
    assert "--max-unavailable=1" in script
    for section in (
        "Detect and contain",
        "Decision authority",
        "Promote or restore",
        "Validate integrity",
        "Switch connections",
        "Roll back",
    ):
        assert section in runbook
