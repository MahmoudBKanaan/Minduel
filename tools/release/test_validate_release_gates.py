from pathlib import Path
import importlib.util

MODULE_PATH = Path(__file__).with_name("validate_release_gates.py")
SPEC = importlib.util.spec_from_file_location("validate_release_gates", MODULE_PATH)
VALIDATOR = importlib.util.module_from_spec(SPEC)
assert SPEC.loader is not None
SPEC.loader.exec_module(VALIDATOR)


def gate(identifier, applicable=True, evidence=None, approvers=None):
    return {
        "id": identifier,
        "applicable": applicable,
        "evidence_paths": [] if evidence is None else evidence,
        "approver_identities": [] if approvers is None else approvers,
    }


def manifest(status="NOT_READY"):
    return {
        "overall_status": status,
        "gates": [gate(identifier) for identifier in VALIDATOR.REQUIRED_GATES],
    }


def test_not_ready_allows_pending_evidence_and_approvals():
    assert VALIDATOR.validate_release_gates(manifest()) == []


def test_release_verification_rejects_not_ready_manifest():
    assert "release verification requires overall_status READY" in VALIDATOR.validate_release_gates(
        manifest(), require_ready=True
    )


def test_ready_rejects_missing_evidence_paths():
    document = manifest("READY")
    for item in document["gates"]:
        item["approver_identities"] = ["release.owner@example.invalid"]
    errors = VALIDATOR.validate_release_gates(document)
    assert len([error for error in errors if "requires evidence paths" in error]) == 12


def test_ready_rejects_missing_approver_identities():
    document = manifest("READY")
    for item in document["gates"]:
        item["evidence_paths"] = ["build/evidence/report.json"]
    errors = VALIDATOR.validate_release_gates(document)
    assert len([error for error in errors if "requires approver identities" in error]) == 12


def test_ready_accepts_complete_applicable_gates():
    document = manifest("READY")
    for item in document["gates"]:
        item["evidence_paths"] = [f"build/evidence/{item['id']}.json"]
        item["approver_identities"] = [f"{item['id'].lower()}-owner@example.invalid"]
    assert VALIDATOR.validate_release_gates(document) == []


def test_ready_ignores_evidence_for_non_applicable_gate():
    document = manifest("READY")
    document["gates"][0]["applicable"] = False
    for item in document["gates"][1:]:
        item["evidence_paths"] = ["build/evidence/report.json"]
        item["approver_identities"] = ["release.owner@example.invalid"]
    assert VALIDATOR.validate_release_gates(document) == []


def test_missing_duplicate_and_unknown_gates_fail():
    document = manifest()
    document["gates"] = document["gates"][1:]
    document["gates"].append(gate("Implementation"))
    document["gates"].append(gate("Invented"))
    errors = VALIDATOR.validate_release_gates(document)
    assert "missing gate: Specification" in errors
    assert "duplicate gate: Implementation" in errors
    assert "unknown gate: Invented" in errors
