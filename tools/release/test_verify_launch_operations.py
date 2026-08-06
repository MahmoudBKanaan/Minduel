from datetime import datetime, timezone

from tools.release.verify_launch_operations import validate


COMMIT = "a" * 40
NOW = datetime(2026, 7, 26, tzinfo=timezone.utc)


def ready_evidence() -> dict:
    return {
        "status": "READY",
        "release_commit": COMMIT,
        "moderation_staffing": {
            "approved": True,
            "staffing_plan_evidence": "evidence/moderation/staffing.yaml",
            "minimum_staffed_moderators": 2,
            "scheduled_moderators": 3,
        },
        "on_call": {
            "approved": True,
            "coverage": "24x7",
            "schedule_evidence": "evidence/on-call/schedule.yaml",
        },
        "escalation": {
            "approved": True,
            "contact_directory_evidence": "evidence/escalation/contacts.yaml",
            "required_functions": [
                "TrustSafety",
                "Engineering",
                "Operations",
                "Security",
                "PrivacyLegal",
            ],
        },
        "training": {
            "approved": True,
            "curriculum_evidence": "evidence/training/curriculum.yaml",
            "completion_evidence": "evidence/training/completions.yaml",
            "expires_at": "2027-07-26T00:00:00Z",
        },
        "approvals": [
            {
                "role": role,
                "approver": f"{role.lower()}-owner",
                "decision": "APPROVE",
                "release_commit": COMMIT,
            }
            for role in ("TrustSafety", "Operations", "Security")
        ],
    }


def test_accepts_complete_commit_bound_operational_readiness():
    assert validate(ready_evidence(), commit=COMMIT, now=NOW) == []


def test_blocks_launch_when_moderation_staffing_is_missing():
    evidence = ready_evidence()
    evidence["moderation_staffing"]["scheduled_moderators"] = 1
    assert any("moderation staffing" in error for error in validate(evidence, commit=COMMIT, now=NOW))


def test_blocks_launch_when_on_call_coverage_is_missing():
    evidence = ready_evidence()
    evidence["on_call"]["coverage"] = "business-hours"
    assert any("on-call coverage" in error for error in validate(evidence, commit=COMMIT, now=NOW))


def test_blocks_launch_when_escalation_contacts_are_incomplete():
    evidence = ready_evidence()
    evidence["escalation"]["required_functions"].remove("PrivacyLegal")
    assert any("functions are incomplete" in error for error in validate(evidence, commit=COMMIT, now=NOW))


def test_blocks_launch_when_training_is_missing_or_expired():
    evidence = ready_evidence()
    evidence["training"]["completion_evidence"] = None
    evidence["training"]["expires_at"] = "2026-07-25T23:59:59Z"
    errors = validate(evidence, commit=COMMIT, now=NOW)
    assert any("training evidence is missing" in error for error in errors)
    assert any("training evidence is expired" in error for error in errors)


def test_blocks_stale_evidence_and_approvals_from_another_commit():
    evidence = ready_evidence()
    evidence["release_commit"] = "b" * 40
    for approval in evidence["approvals"]:
        approval["release_commit"] = "b" * 40
    errors = validate(evidence, commit=COMMIT, now=NOW)
    assert any("not READY for this release commit" in error for error in errors)
    assert any("approvals missing" in error for error in errors)
