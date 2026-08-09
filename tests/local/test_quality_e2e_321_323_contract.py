"""Static contract for the local evidence gates introduced by checklist 321–323."""
from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]


def text(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")


def test_accessibility_runner_requires_all_eight_evidence_states() -> None:
    runner = text("scripts/run_accessibility_e2e.py")
    device_test = text("android/app/src/androidTest/kotlin/com/minduel/app/Phase9CriticalScreensUiTest.kt")
    for state in (
        "english", "arabic-rtl", "talkback-semantics", "large-text", "contrast",
        "reduced-motion", "offline", "error-state",
    ):
        assert f'"{state}"' in runner
        assert f'"{state}"' in device_test
    assert "captureToImage" in device_test
    assert "printToString" in device_test
    assert "ContrastTokens.verifyAll" in device_test
    assert "ReducedMotionPolicy.durationMs" in device_test


def test_security_runner_covers_every_requested_negative_case() -> None:
    runner = text("scripts/run_local_security_negative.py").lower()
    live = text("tests/local/test_live_security_negative.py").lower()
    combined = runner + live
    for requirement in (
        "bola/idor", "command forgery", "stale sequence", "score duplication", "early reveal",
        "strike leakage", "oversized payload", "injection", "account enumeration",
    ):
        assert requirement in combined
    assert "minduel_live_acceptance" in combined


def test_capacity_configuration_is_bounded_and_spans_every_local_dependency() -> None:
    config = yaml.safe_load((ROOT / "config/local-capacity.yaml").read_text(encoding="utf-8"))
    assert max(config["rest"]["concurrencySteps"]) <= 16
    assert max(config["websocket"]["concurrencySteps"]) <= 8
    assert config["postgresql"]["durationSeconds"] <= 10
    assert config["redis"]["requests"] <= 2_000
    assert config["commercialCapacityClaim"] is False
    runner = text("scripts/run_local_capacity.py")
    for dependency in ("rest", "websocket", "postgresql", "redis", "matching", "LiveKit", "TURN"):
        assert dependency.lower() in runner.lower()
    assert "MediaAdmissionAndMetricsTest" in runner
    assert "Phase8EncryptedMediaNetworkIntegrationTest" in runner


def test_full_local_acceptance_invokes_all_three_gates() -> None:
    acceptance = text("scripts/local_acceptance.py")
    for script in ("run_accessibility_e2e.py", "run_local_security_negative.py", "run_local_capacity.py"):
        assert script in acceptance
