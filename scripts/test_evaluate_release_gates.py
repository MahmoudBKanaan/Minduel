import importlib.util
import json
from datetime import datetime, timezone
from pathlib import Path

import yaml


SCRIPT = Path(__file__).with_name("evaluate-release-gates.py")
SPEC = importlib.util.spec_from_file_location("evaluate_release_gates", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
assert SPEC.loader
SPEC.loader.exec_module(MODULE)

NOW = datetime(2026, 7, 26, tzinfo=timezone.utc)
COMMIT = "a" * 40
DIGESTS = {"androidAab": "sha256:" + ("b" * 64), "backend": "sha256:" + ("c" * 64)}


def pack_and_gates(root: Path) -> tuple[Path, dict]:
    pack = root / "pack"
    (pack / "gates").mkdir(parents=True)
    approval = {
        "role": "Security",
        "approval_id": "approval-123",
        "approver": "security-owner",
        "decision": "APPROVE",
        "approved_at": "2026-07-25T01:00:00Z",
        "authentication": "github-protected-environment",
        "release_commit": COMMIT,
        "artifact_digests": DIGESTS,
    }
    result = {
        "status": "PASS",
        "environment": "release-candidate",
        "generated_at": "2026-07-25T00:00:00Z",
        "release_commit": COMMIT,
        "artifact_digests": DIGESTS,
        "approvals": [approval],
    }
    evidence = pack / "gates/security.yaml"
    evidence.write_text(yaml.safe_dump(result), encoding="utf-8")
    manifest = {
        "releaseId": "release-123",
        "commit": COMMIT,
        "artifactDigests": DIGESTS,
        "files": [],
    }
    (pack / "manifest.json").write_text(json.dumps(manifest), encoding="utf-8")
    gates = {
        "result_contract": {
            "required_fields": [
                "status",
                "environment",
                "generated_at",
                "release_commit",
                "artifact_digests",
                "approvals",
            ],
            "pass_status": "PASS",
            "production_environment": "release-candidate",
            "approval_authentication": "github-protected-environment",
        },
        "gates": [
            {
                "id": "security",
                "evidence_paths": ["gates/security.yaml"],
                "validity_days": 30,
                "approval_roles": ["Security"],
            }
        ],
    }
    gates_path = pack / "gates.yaml"
    gates_path.write_text(yaml.safe_dump(gates), encoding="utf-8")
    manifest["files"] = [
        {"path": "gates/security.yaml", "sha256": MODULE.sha256(evidence)},
        {"path": "gates.yaml", "sha256": MODULE.sha256(gates_path)},
    ]
    (pack / "manifest.json").write_text(json.dumps(manifest), encoding="utf-8")
    return pack, gates


def test_passes_hash_fresh_commit_digest_environment_and_approval_checks(tmp_path: Path):
    pack, gates = pack_and_gates(tmp_path)
    assert MODULE.evaluate(pack, gates, "production", NOW)["status"] == "PASS"


def test_fails_tampering_expiry_status_environment_digest_and_approval(tmp_path: Path):
    pack, gates = pack_and_gates(tmp_path)
    evidence = pack / "gates/security.yaml"
    document = yaml.safe_load(evidence.read_text(encoding="utf-8"))
    document.update(
        {
            "status": "FAIL",
            "environment": "development",
            "generated_at": "2025-01-01T00:00:00Z",
            "artifact_digests": {"backend": DIGESTS["backend"]},
            "approvals": [],
        }
    )
    evidence.write_text(yaml.safe_dump(document), encoding="utf-8")
    result = MODULE.evaluate(pack, gates, "production", NOW)
    assert result["status"] == "FAIL"
    assert any("hash mismatch" in error for error in result["errors"])
    assert any("expired evidence" in error for error in result["errors"])
    assert any("non-passing status" in error for error in result["errors"])
    assert any("wrong evidence environment" in error for error in result["errors"])
    assert any("artifact digest mismatch" in error for error in result["errors"])
    assert any("missing approvals" in error for error in result["errors"])
