"""Structural tests that fake adapters and LiveKit harness sources exist (2170–2171)."""

from __future__ import annotations

from pathlib import Path

SUPPORT = Path(__file__).resolve().parents[2] / "backend" / "test-support" / "src"


def test_fake_adapter_sources_exist():
    main = SUPPORT / "main" / "java" / "com" / "minduel" / "testsupport" / "fakes"
    required = [
        "FailureMode.java",
        "FakeAdapterException.java",
        "FakeGoogleIdentityAdapter.java",
        "FakePasskeyAdapter.java",
        "FakeEmailAdapter.java",
        "FakeFcmAdapter.java",
        "FakeKmsAdapter.java",
        "FakeSecretManagerAdapter.java",
        "FakeProcessorAdapter.java",
    ]
    for name in required:
        assert (main / name).is_file(), name
    test = SUPPORT / "test" / "java" / "com" / "minduel" / "testsupport" / "fakes" / "FakeAdaptersTest.java"
    assert test.is_file()
    body = test.read_text(encoding="utf-8")
    assert "FailureMode.TIMEOUT" in body
    assert "FakeProcessorAdapter" in body


def test_livekit_harness_sources_exist():
    main = SUPPORT / "main" / "java" / "com" / "minduel" / "testsupport" / "livekit"
    assert (main / "LiveKitIntegrationHarness.java").is_file()
    assert (main / "LiveKitTestParticipant.java").is_file()
    harness = (main / "LiveKitIntegrationHarness.java").read_text(encoding="utf-8")
    assert "1.13.5" in harness
    assert "TwoParticipantSession" in harness
    participant = (main / "LiveKitTestParticipant.java").read_text(encoding="utf-8")
    assert "android-test-" in participant
    test = (
        SUPPORT
        / "test"
        / "java"
        / "com"
        / "minduel"
        / "testsupport"
        / "livekit"
        / "LiveKitIntegrationHarnessTest.java"
    )
    assert test.is_file()
