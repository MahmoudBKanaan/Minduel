from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]


def test_required_ddos_runbooks_have_response_recovery_and_evidence_sections() -> None:
    names = (
        "ddos-network.md",
        "http-flood.md",
        "websocket-flood.md",
        "queue-abuse.md",
        "livekit-turn-exhaustion.md",
        "cost-attack.md",
    )
    for name in names:
        text = (ROOT / "docs" / "runbooks" / name).read_text(encoding="utf-8")
        assert "## Trigger and safety" in text
        assert "## Containment" in text
        assert "## Validation and recovery" in text
        assert "## Evidence" in text


def test_external_exercise_cannot_claim_completion_without_provider_approvals() -> None:
    evidence = yaml.safe_load(
        (ROOT / "docs" / "operations" / "controlled-ddos-abuse-evidence.yaml").read_text(
            encoding="utf-8"
        )
    )
    assert evidence["status"] == "AWAITING_PROVIDER_APPROVAL"
    assert evidence["production-targeting"] == "forbidden"
    assert evidence["release-decision"] == "BLOCKED_PENDING_APPROVAL_AND_EXECUTION"
    assert all(value is None for value in evidence["approvals"].values())
    assert evidence["execution"]["started-at"] is None
    assert evidence["execution"]["completed-at"] is None
