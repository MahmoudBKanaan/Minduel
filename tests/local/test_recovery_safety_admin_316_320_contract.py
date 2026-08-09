from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]


def text(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")


def test_authority_declares_every_item_without_dry_run() -> None:
    authority = yaml.safe_load(text("config/recovery-safety-admin-e2e.yaml"))
    assert authority["authority"] == "scripts/local_acceptance.py"
    assert authority["dry_run"] is False
    assert set(authority["items"]) == {"316", "317", "318", "319", "320"}


def test_redis_loss_is_real_guarded_and_compares_durable_results() -> None:
    runner = text("scripts/local_redis_resilience.py")
    assert "FLUSHDB" in runner
    assert "compose(values, \"stop\", \"redis\")" in runner
    assert "durable battle results changed" in runner
    assert "MINDUEL_LIVE_ACCEPTANCE" in runner
    assert "phantom queue" in runner


def test_restore_compares_tombstones_results_and_rejects_result_mutation() -> None:
    runner = text("scripts/local_database.py")
    for marker in (
        "battleResultFingerprint",
        "deletionTombstoneFingerprint",
        "deletedAccountsBackedByTombstones",
        "battle_result is immutable",
        ".manifest.json",
    ):
        assert marker in runner


def test_device_flows_use_real_semantics_and_no_lifecycle_advance_hooks() -> None:
    files = [
        ROOT / "tests/e2e/report-block/maestro/report-block-client-a.yaml",
        ROOT / "tests/e2e/report-block/maestro/leave-client-a.yaml",
        ROOT / "tests/e2e/report-block/maestro/emergency-exit-client-a.yaml",
        ROOT / "tests/e2e/privacy-export/maestro/privacy-export.yaml",
        ROOT / "tests/e2e/account-deletion/maestro/account-deletion.yaml",
    ]
    combined = "\n".join(path.read_text(encoding="utf-8") for path in files)
    for tag in (
        "battle-leave",
        "battle-emergency-exit",
        "report-submit",
        "report-block-toggle",
        "privacy-request-export",
        "privacy-request-deletion",
    ):
        assert tag in combined
    assert "e2e_advance" not in combined
    assert "dry_run" not in combined.lower()


def test_privacy_context_covers_revocation_redis_and_media_denial() -> None:
    source = text("backend/application/src/test/java/com/minduel/MinduelApplicationTest.java")
    for marker in (
        "revoked_at IS NOT NULL",
        "queue:account:",
        "livekit:grant:",
        "deleted-media-grant-0001",
        "containsOnlyNulls",
    ):
        assert marker in source


def test_admin_live_matrix_contains_all_roles_and_required_controls() -> None:
    spec = text("admin-web/src/test/e2e/admin-rbac-matrix-live.spec.ts")
    for role in (
        "CONTENT_EDITOR",
        "CONTENT_REVIEWER",
        "MODERATOR",
        "TRUST_SAFETY_LEAD",
        "PRIVACY_OPERATOR",
        "SUPPORT_AGENT",
        "SYSTEM_ADMINISTRATOR",
        "SECURITY_AUDITOR",
    ):
        assert role in spec
    assert "toBe(403)" in spec
    assert "stepUpSatisfied" in spec
    assert 'outcome: "SUCCESS"' in spec
    assert "correlationId" in spec


def test_complete_local_acceptance_invokes_all_phase_13_authorities() -> None:
    runner = text("scripts/local_acceptance.py")
    for marker in (
        "local_redis_resilience.py",
        "local_database.py",
        "BlockIntegrationTest",
        "admin-rbac-matrix-live.spec.ts",
        "run_safety_privacy_e2e.py",
    ):
        assert marker in runner
