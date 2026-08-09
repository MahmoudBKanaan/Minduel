"""Contracts for the local soak, failure evidence, and Phase 13 exit gate."""
from pathlib import Path
import sys

import yaml


ROOT = Path(__file__).resolve().parents[2]


def source(relative: str) -> str:
    return (ROOT / relative).read_text(encoding="utf-8")


def test_soak_is_multi_hour_bounded_and_checks_every_requested_leak_class() -> None:
    config = yaml.safe_load(source("config/local-soak.yaml"))
    assert config["durationHours"] >= config["minimumAcceptanceHours"] >= 2
    assert config["sampleIntervalSeconds"] <= 60
    runner = source("scripts/run_local_soak.py")
    for evidence in (
        "memoryGrowthBytesByService", "presenceKeys", "expiredActiveReservations",
        "liveKitRooms", "maximumReplayEventsPerRecipient", "websocket_churn",
    ):
        assert evidence in runner
    assert "acceptanceEligible" in runner
    assert "--smoke" in runner
    assert "duration is not Phase 13 eligible" in runner


def test_failure_collector_has_all_required_artifact_classes_and_forbids_audio() -> None:
    collector = source("scripts/e2e_failure_evidence.py")
    for artifact in (
        "screencap", "screenrecord", "logcat", "trace-excerpt-15m.txt",
        "database-state-references.json", "compose-stats.txt", "container-logs-15m.txt",
        "noAudioContent", "audioCaptured",
    ):
        assert artifact in collector
    playwright = source("admin-web/playwright.config.ts")
    assert 'screenshot: "only-on-failure"' in playwright
    assert 'video: "retain-on-failure"' in playwright
    assert 'trace: "retain-on-failure"' in playwright
    for runner in (
        "scripts/local_acceptance.py", "scripts/run_android_e2e.py",
        "scripts/run_extended_e2e.py", "scripts/run_safety_privacy_e2e.py",
        "scripts/run_accessibility_e2e.py", "scripts/run_local_security_negative.py",
        "scripts/run_local_capacity.py", "scripts/run_local_soak.py",
    ):
        assert "collect_failure_bundle" in source(runner)


def test_failure_evidence_redacts_tokens_and_local_secret_values() -> None:
    sys.path.insert(0, str(ROOT / "scripts"))
    from e2e_failure_evidence import redact

    secret = "local-test-password-value"
    output = redact(
        f"Authorization: Bearer eyJabc.def.ghi password={secret}",
        {"POSTGRES_PASSWORD": secret},
    )
    assert "eyJabc" not in output
    assert secret not in output
    assert "[REDACTED" in output


def test_phase13_is_one_command_fail_closed_and_covers_all_workflows() -> None:
    config = yaml.safe_load(source("config/phase13-local-exit.yaml"))
    orchestrator = source("scripts/phase13_acceptance.py")
    evaluator = source("scripts/phase13_exit.py")
    assert "local_acceptance.py" in orchestrator
    assert "run_local_soak.py" in orchestrator
    assert "phase13-exit.json" in orchestrator
    assert "input(" not in orchestrator
    assert len(config["requiredAcceptanceSteps"]) >= 17
    for check in (
        "completeAcceptancePassed", "everyRequiredWorkflowExecuted", "soakWasMultiHour",
        "noAuthoritativePlaceholdersOrManualPrompts", "everyFailureHasCompleteDiagnostics",
        "noAudioEvidence", "immutableCleanCommit",
    ):
        assert check in evaluator


def test_authoritative_phase13_runtime_has_no_placeholder_or_prompt_pattern() -> None:
    config = yaml.safe_load(source("config/phase13-local-exit.yaml"))
    for relative in config["authoritativeRuntimeFiles"]:
        content = source(relative)
        for forbidden in config["forbiddenRuntimePatterns"]:
            assert forbidden not in content, f"{relative} contains {forbidden!r}"
