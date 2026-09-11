from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]


def text(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")


def test_postgres_has_encrypted_automated_pitr_and_finite_retention():
    main = text("infrastructure/terraform/modules/postgres/main.tf")
    variables = text("infrastructure/terraform/modules/postgres/variables.tf")
    assert "encryption_key_name" in main
    assert "enabled                        = true" in main
    assert "point_in_time_recovery_enabled = true" in main
    assert "transaction_log_retention_days" in main
    assert "var.backup_retention_count == 35" in variables
    assert "var.transaction_log_archive_interval_minutes <= 15" in variables


def test_backup_key_is_separate_owned_and_restore_access_is_restricted():
    main = text("infrastructure/terraform/modules/backups/main.tf")
    variables = text("infrastructure/terraform/modules/backups/variables.tf")
    assert "var.kms_key_name != var.primary_data_kms_key_name" in main
    assert "backup_key_rotation_owner" in variables
    assert 'role     = "roles/storage.objectViewer"' in main
    assert 'role     = "roles/compute.storageAdmin"' in main


def test_every_backup_location_is_allow_listed_and_in_inventory():
    main = text("infrastructure/terraform/modules/backups/main.tf")
    inventory = yaml.safe_load(text("docs/privacy/data-inventory.yaml"))
    assert "approved_backup_locations" in main
    regions = {
        region
        for row in inventory["storage_regions"]
        for region in row["regions"]
    }
    assert regions == {"me-central2"}
    assert inventory["review_status"] == "LEGAL_APPROVAL_REQUIRED_FOR_ANY_ADDITIONAL_LOCATION"


def test_non_database_backup_classes_have_finite_encrypted_policies():
    variables = text("infrastructure/terraform/modules/backups/variables.tf")
    main = text("infrastructure/terraform/modules/backups/main.tf")
    for name in (
        "object_storage",
        "configuration",
        "terraform_state",
        "secrets_metadata",
        "audit_artefacts",
    ):
        assert name in variables
    assert "default_kms_key_name = var.kms_key_name" in main
    assert "age = each.value.retention_days" in main
    assert "retention_period = each.value.retention_days * 86400" in main
    assert "is_locked        = true" in main
    assert "policy.retention_days > 0 && policy.retention_days <= 1825" in variables


def test_redis_persistence_is_operational_only_and_rebuilds_from_authority():
    main = text("infrastructure/terraform/modules/redis/main.tf")
    variables = text("infrastructure/terraform/modules/redis/variables.tf")
    readme = text("infrastructure/terraform/modules/redis/README.md")
    assert "appendfsync everysec" in main
    assert 'save ""' in main
    assert '"operational_recovery_only"' in variables
    assert '"postgresql_rules_and_active_sessions"' in variables
    assert "must never be restored from Redis" in readme
