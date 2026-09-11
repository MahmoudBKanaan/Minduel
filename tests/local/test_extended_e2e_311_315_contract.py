from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
CATALOGUE = ROOT / "config/extended-e2e-scenarios.yaml"
RUNNER = ROOT / "scripts/run_extended_e2e.py"


def test_all_explicit_311_outcome_scenarios_are_authoritative_and_live() -> None:
    data = yaml.safe_load(CATALOGUE.read_text(encoding="utf-8"))
    assert data["authority"] == "scripts/run_extended_e2e.py"
    assert data["dry_run"] is False
    required = {
        "three-strike", "five-strike", "double-disqualification", "tie", "zero-score",
        "maximum-score", "duplicate-command", "timeout", "progression-cap",
    }
    assert required <= set(data["scenarios"])
    for name in required:
        definition = data["scenarios"][name]
        assert definition["layer"] == "backend-integration"
        assert definition.get("required_marker") or definition.get("required_markers")


def test_audio_scenario_proves_pcm_mute_audio_only_and_no_recording() -> None:
    definition = yaml.safe_load(CATALOGUE.read_text(encoding="utf-8"))["scenarios"]["audio-e2e"]
    assert set(definition["proves"]) == {
        "both_receive_decrypted_pcm", "immediate_mute", "opus_mono", "no_video", "no_recording",
    }
    java = (ROOT / "backend/battle/src/test/java/com/minduel/battle/infrastructure/livekit/Phase8EncryptedMediaNetworkIntegrationTest.java").read_text(encoding="utf-8")
    go = (ROOT / "tests/media/phase8-client/main.go").read_text(encoding="utf-8")
    assert "bothParticipantsHearRemoteAudioAndMuteStopsFramesWithoutVideoOrRecording" in java
    assert "MICROPHONE_MUTED_IMMEDIATELY" in go
    assert "E2EE_AUDIO_RECEIVED" in go


def test_route_scenario_is_capability_aware_and_uses_real_ui_controls() -> None:
    runner = RUNNER.read_text(encoding="utf-8")
    assert '"dumpsys", "audio"' in runner
    assert '"wiredReported"' in runner and '"bluetoothReported"' in runner
    for flow in (ROOT / "tests/e2e/audio-route-change/maestro").glob("client-?.yaml"):
        text = flow.read_text(encoding="utf-8")
        assert "battle-audio-route-toggle" in text
        assert "battle-remote-audio-subscribed" in text


def test_network_fault_restores_radios_and_enforces_grace() -> None:
    runner = RUNNER.read_text(encoding="utf-8")
    assert '"wifi", "disable"' in runner and '"wifi", "enable"' in runner
    assert '"data", "disable"' in runner and '"data", "enable"' in runner
    assert "device API remained reachable after network fault injection" in runner
    assert "elapsed < 60" in runner
    post = (ROOT / "tests/e2e/direct-network-reconnect/maestro/post-fault.yaml").read_text(encoding="utf-8")
    assert "battle-media-connected" in post and "battle-remote-audio-subscribed" in post


def test_backend_restart_targets_only_compose_backend_and_waits_for_health() -> None:
    runner = RUNNER.read_text(encoding="utf-8")
    assert "label=com.docker.compose.service=backend" in runner
    assert '["docker", "restart", containers[0]]' in runner
    assert '"{{.State.Health.Status}}"' in runner
    assert 'health.stdout.strip() == "healthy"' in runner


def test_extended_pack_is_in_authoritative_local_acceptance() -> None:
    acceptance = (ROOT / "scripts/local_acceptance.py").read_text(encoding="utf-8")
    assert "extended-battle-and-audio-e2e" in acceptance
    assert "two-device-route-network-restart-e2e" in acceptance
    for scenario in yaml.safe_load(CATALOGUE.read_text(encoding="utf-8"))["scenarios"]:
        assert f'"{scenario}"' in acceptance
