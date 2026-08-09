from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
RUNNER = ROOT / "scripts" / "run_android_e2e.py"


def test_runner_installs_a_debuggable_apk_on_exactly_two_real_adb_targets() -> None:
    text = RUNNER.read_text(encoding="utf-8")
    assert '"install", "-r", "-t"' in text
    assert "exactly two authorized ADB targets are required" in text
    assert 're.search(r"\\bDEBUGGABLE\\b"' in text
    assert 'f"--device={serial}"' in text
    assert '"dryRun": False' in text
    assert "ThreadPoolExecutor(max_workers=2)" in text


def test_first_run_uses_real_magic_link_and_one_hundred_ui_answers() -> None:
    request = (ROOT / "tests/e2e/first-run-en/maestro/first-run-en-request-link.yaml").read_text(encoding="utf-8")
    complete = (ROOT / "tests/e2e/first-run-en/maestro/first-run-en-complete.yaml").read_text(encoding="utf-8")
    runner = RUNNER.read_text(encoding="utf-8")
    assert "Adult Eligibility Confirmation" in request
    assert "Terms of Service" in request and "Privacy & Community Rules" in request
    assert "Send Link" in request and "E2E_MAGIC_LINK_TOKEN" in complete
    assert "wait_for_magic_link" in runner and "127.0.0.1:8025" in runner
    assert "times: 100" in complete and "assessment-answer-yes" in complete
    assert "assessment_complete_synthetic" not in complete
    assert "Assessment Results" in complete and "Confidence:.*" in complete


def test_two_client_matching_flows_are_concurrent_and_do_not_use_runtime_fixtures() -> None:
    runner = RUNNER.read_text(encoding="utf-8")
    assert "return run_pair(maestro, serials, flows" in runner
    for scenario in ("competition-match", "random-match"):
        data = yaml.safe_load((ROOT / "tests/e2e" / scenario / "scenario.yaml").read_text(encoding="utf-8"))
        assert data["clients"]["count"] == 2
        assert data["drivers"]["maestro"]["dry_run"] is False
        assert data["drivers"]["maestro"]["execution"] == "concurrent_live_devices"
        flows = list((ROOT / "tests/e2e" / scenario / "maestro").glob("*-client-?.yaml"))
        assert len(flows) == 2
        assert all("e2e_" not in flow.read_text(encoding="utf-8") for flow in flows)


def test_random_negotiation_requires_four_real_options() -> None:
    for flow in (ROOT / "tests/e2e/random-match/maestro").glob("*-client-?.yaml"):
        text = flow.read_text(encoding="utf-8")
        for index in range(4):
            assert f"battle-competition-option-{index}" in text
        assert "match-accept" in text


def test_ten_round_flow_drives_every_protocol_phase_without_shortcuts() -> None:
    for flow in (ROOT / "tests/e2e/ten-round-all-fair/maestro").glob("*-client-?.yaml"):
        text = flow.read_text(encoding="utf-8")
        assert "times: 10" in text
        for marker in (
            "battle-answer-action",
            "battle-score-7",
            "battle-score-submit",
            "battle-score-received",
            "battle-fair",
            "battle-discussion-ready",
            "battle-next-round-ready",
            "match-result-screen",
        ):
            assert marker in text
        assert "e2e_complete_ten_rounds" not in text
        assert "assertNotVisible" in text


def test_android_e2e_is_part_of_authoritative_local_acceptance() -> None:
    acceptance = (ROOT / "scripts/local_acceptance.py").read_text(encoding="utf-8")
    assert '"two-device-android-e2e"' in acceptance
    assert "run_android_e2e.py" in acceptance
    for scenario in ("first-run-en", "competition-match", "random-match", "ten-round-all-fair"):
        assert f'"{scenario}"' in acceptance
