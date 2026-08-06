from pathlib import Path

from tools.release.validate_release_candidate import REQUIRED_APPROVAL_ROLES, validate


def complete(commit: str, evidence: str):
    gates = {"overall_status": "READY", "gates": [{"id": gate, "applicable": True, "evidence_paths": [evidence], "approver_identities": ["owner"]} for gate in __import__("tools.release.validate_release_gates", fromlist=["REQUIRED_GATES"]).REQUIRED_GATES]}
    defects = {"status": "READY", "release_commit": commit, "unresolved": {"critical": 0, "high": 0}}
    approvals = {"approvals": [{"role": role, "approver": f"{role}@example.invalid", "decision": "APPROVE", "release_commit": commit} for role in REQUIRED_APPROVAL_ROLES]}
    store = {"status": "READY", "release_commit": commit, "package_name": "com.minduel", "version_code": 1, "privacy_policy_url": "https://example.invalid/privacy", "data_safety_evidence": "DS-1", "ugc_moderation_evidence": "UGC-1", "content_rating_evidence": "CR-1", "signing_evidence": "SIG-1", "staged_rollout_percent": 5}
    return gates, defects, approvals, store


def test_complete_candidate_passes(tmp_path: Path, monkeypatch):
    monkeypatch.setattr(
        "tools.release.validate_release_candidate.a11y_block.evaluate",
        lambda _root: [],
    )
    evidence = tmp_path / "evidence.json"
    evidence.write_text("{}", encoding="utf-8")
    documents = complete("a" * 40, evidence.name)
    assert validate(*documents, tmp_path, "a" * 40) == []


def test_wrong_commit_and_open_high_defect_fail(tmp_path: Path, monkeypatch):
    monkeypatch.setattr(
        "tools.release.validate_release_candidate.a11y_block.evaluate",
        lambda _root: [],
    )
    evidence = tmp_path / "evidence.json"
    evidence.write_text("{}", encoding="utf-8")
    gates, defects, approvals, store = complete("a" * 40, evidence.name)
    defects["unresolved"]["high"] = 1
    errors = validate(gates, defects, approvals, store, tmp_path, "b" * 40)
    assert any("defect" in error for error in errors)
    assert any("missing approvals" in error for error in errors)
