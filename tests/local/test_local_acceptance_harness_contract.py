from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]


def test_local_acceptance_is_clean_volume_live_network_and_always_collects_evidence() -> None:
    text = (ROOT / "scripts" / "local_acceptance.py").read_text(encoding="utf-8")
    assert 'RESET_CONFIRMATION = "RESET MINDUEL LOCAL"' in text
    assert '"stack-reset-start-seed"' in text
    assert "test_live_rest_contracts.py" in text
    assert "test_live_websocket_contract.py" in text
    assert "MinduelApplicationTest" in text
    assert '"-Pdatabase-integration"' in text
    assert "Phase8EncryptedMediaNetworkIntegrationTest" in text
    assert "finally:" in text and "run.collect()" in text and "run.write_manifest()" in text
    assert "compose-logs.txt" in text and "liveKitCloudUsed" in text


def test_local_e2e_scenarios_have_resolved_artifacts_and_executable_status() -> None:
    for path in (ROOT / "tests" / "e2e").glob("*/scenario.yaml"):
        scenario = yaml.safe_load(path.read_text(encoding="utf-8"))
        serialized = path.read_text(encoding="utf-8")
        assert "PENDING_RELEASE_ARTEFACT" not in serialized
        assert scenario["release_gate"]["status"] == "READY_FOR_LOCAL_EXECUTION"
        assert scenario["release_artefacts"]["android_apk"].endswith(
            "app-production-standardLayout-localReview.apk"
        )


def test_live_contract_runner_enumerates_both_openapi_documents() -> None:
    support = (ROOT / "tests" / "local" / "live_support.py").read_text(encoding="utf-8")
    rest = (ROOT / "tests" / "local" / "test_live_rest_contracts.py").read_text(encoding="utf-8")
    assert '"minduel-v1.yaml"' in support and '"minduel-admin-v1.yaml"' in support
    assert "operations(PARTICIPANT)" in rest and "operations(ADMIN)" in rest
    assert "status < 500" in rest and "returned undocumented HTTP" in rest


def test_media_suite_requires_real_encrypted_and_turn_relay_test() -> None:
    suite = yaml.safe_load((ROOT / "tests" / "suites" / "integration.yaml").read_text(encoding="utf-8"))
    command = next(item for item in suite["commands"] if item["id"] == "integration-livekit-harness")
    argv = " ".join(command["argv"])
    assert command["required"] is True
    assert "Phase8EncryptedMediaNetworkIntegrationTest" in argv
    media_test = (ROOT / "backend" / "battle" / "src" / "test" / "java" / "com" / "minduel" / "battle" / "infrastructure" / "livekit" / "Phase8EncryptedMediaNetworkIntegrationTest.java").read_text(encoding="utf-8")
    assert "exchangesEncryptedAudioWhenDirectCandidatesAreForbidden" in media_test
    assert "ICETransportPolicyRelay" in (ROOT / "tests" / "media" / "phase8-client" / "main.go").read_text(encoding="utf-8")


def test_local_collector_can_read_docker_desktop_sources_without_privilege_escalation() -> None:
    compose = yaml.safe_load((ROOT / "infrastructure" / "compose" / "compose.yaml").read_text(encoding="utf-8"))
    collector = compose["services"]["otel-collector"]
    assert collector["user"] == "0:0"
    assert "no-new-privileges:true" in collector["security_opt"]
    assert "/var/run/docker.sock:/var/run/docker.sock:ro" in collector["volumes"]
    assert not collector.get("ports")
