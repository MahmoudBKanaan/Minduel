from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def text(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")


def test_make_exposes_phase_14_operator_commands() -> None:
    makefile = text("Makefile")
    for target in (
        "local-stop:",
        "local-reset:",
        "local-test:",
        "local-backup:",
        "local-restore-smoke:",
    ):
        assert target in makefile
    assert 'reset --confirm "$(CONFIRM)"' in makefile


def test_stop_preserves_volumes_and_reset_is_deliberately_destructive() -> None:
    stack = text("scripts/local_stack.py")
    assert 'expected = "RESET MINDUEL LOCAL"' in stack
    assert 'compose(values["MINDUEL_NETWORK_PROFILE"], "down", "--timeout", "30", "--remove-orphans")' in stack
    assert 'compose(values["MINDUEL_NETWORK_PROFILE"], "down", "--volumes", "--remove-orphans")' in stack
    assert "generate_local_environment(" in stack
    assert "force=True," in stack
    assert "start()" in stack
    stop_body = stack[stack.index("def stop()") : stack.index("def reset(")]
    assert '"--volumes"' not in stop_body
    assert "removed = before - _project_volumes()" in stop_body


def test_local_test_orchestrates_every_required_live_surface_without_reset() -> None:
    runner = text("scripts/local_test.py")
    for required in (
        "verify_local_source.py",
        "test_live_rest_contracts.py",
        "test_live_websocket_contract.py",
        "Phase8EncryptedMediaNetworkIntegrationTest",
        "test:e2e",
        "run_android_e2e.py",
    ):
        assert required in runner
    assert '"reset"' not in runner
    assert '"destructive": False' in runner


def test_backup_and_restore_smoke_use_an_external_dump_and_fresh_volume() -> None:
    database = text("scripts/local_database.py")
    assert 'ROOT / "build" / "local-backups"' in database
    assert '"restore-smoke"' in database
    assert "newest local backup" in database
    assert 'volume = f"minduel-restore-test-{suffix}"' in database
    assert '["docker", "volume", "create", volume]' in database
    assert '"exec", "-T", "postgres", "pg_dump", "--format=custom"' in database


def test_device_operator_guide_covers_all_required_topics() -> None:
    guide = text("docs/engineering/local-device-and-operator-guide.md").lower()
    for topic in (
        "two android emulators",
        "physical devices over usb/lan",
        "local ca installation",
        "microphone and audio",
        "two-client execution",
        "magic-link mail retrieval",
        "administrator login and step-up",
        "troubleshooting",
    ):
        assert topic in guide


def test_local_security_relaxations_are_documented_and_enforced() -> None:
    policy = text("docs/security/local-only-relaxations.md")
    verifier = text("scripts/verify_local_security_boundary.py")
    guard = text("backend/application/src/main/java/com/minduel/config/LocalOnlySecurityGuard.java")
    build = text("scripts/local_build.py")
    assert "LocalOnlySecurityGuard" in policy
    assert "verify_local_security_boundary.py" in policy
    assert "local-provider-enabled" in guard
    assert 'profiles.contains("local")' in guard
    assert "verify_local_security_boundary.py" in build
    assert "Android release" in verifier
    assert "Local Compose isolation" in verifier
