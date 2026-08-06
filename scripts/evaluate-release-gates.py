#!/usr/bin/env python3
"""Validate a release evidence pack against every configured release gate."""
from __future__ import annotations

import argparse
import hashlib
import json
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import yaml


def sha256(path: Path) -> str:
    return "sha256:" + hashlib.sha256(path.read_bytes()).hexdigest()


def parse_time(value: Any) -> datetime:
    parsed = datetime.fromisoformat(str(value).replace("Z", "+00:00"))
    if parsed.tzinfo is None:
        raise ValueError("timestamp lacks timezone")
    return parsed.astimezone(timezone.utc)


def evaluate(pack: Path, gates: dict, environment: str, now: datetime | None = None) -> dict:
    now = now or datetime.now(timezone.utc)
    errors: list[str] = []
    manifest = json.loads((pack / "manifest.json").read_text(encoding="utf-8"))
    expected_files = {
        record["path"]: record["sha256"] for record in manifest.get("files", []) if isinstance(record, dict)
    }
    for relative, expected_hash in expected_files.items():
        path = pack / relative
        if not path.is_file() or path.is_symlink() or sha256(path) != expected_hash:
            errors.append(f"evidence hash mismatch: {relative}")
    packed_gates = yaml.safe_load((pack / "gates.yaml").read_text(encoding="utf-8"))
    if packed_gates != gates:
        errors.append("evaluated gate catalogue differs from the immutable packed catalogue")

    contract = gates.get("result_contract", {})
    required_fields = set(contract.get("required_fields", []))
    expected_environment = contract.get("production_environment")
    if environment != "production":
        errors.append("gate evaluation is restricted to the production release decision")

    artifact_digests = manifest.get("artifactDigests", {})
    gate_results: list[dict] = []
    for gate in gates.get("gates", []):
        gate_errors: list[str] = []
        for relative in gate.get("evidence_paths", []):
            evidence_path = pack / relative
            if relative not in expected_files or not evidence_path.is_file() or evidence_path.is_symlink():
                gate_errors.append(f"mandatory path absent from pack: {relative}")
                continue
            document = yaml.safe_load(evidence_path.read_text(encoding="utf-8"))
            if not isinstance(document, dict):
                gate_errors.append(f"invalid gate result: {relative}")
                continue
            missing_fields = required_fields - document.keys()
            if missing_fields:
                gate_errors.append(f"missing fields in {relative}: {', '.join(sorted(missing_fields))}")
            if document.get("status") != contract.get("pass_status"):
                gate_errors.append(f"non-passing status: {relative}")
            if document.get("environment") != expected_environment:
                gate_errors.append(f"wrong evidence environment: {relative}")
            if document.get("release_commit") != manifest.get("commit"):
                gate_errors.append(f"wrong release commit: {relative}")
            if document.get("artifact_digests") != artifact_digests:
                gate_errors.append(f"release artifact digest mismatch: {relative}")
            try:
                generated = parse_time(document.get("generated_at"))
                if generated > now + timedelta(minutes=5):
                    gate_errors.append(f"future evidence timestamp: {relative}")
                if now - generated > timedelta(days=int(gate["validity_days"])):
                    gate_errors.append(f"expired evidence: {relative}")
            except (TypeError, ValueError):
                gate_errors.append(f"invalid evidence timestamp: {relative}")
            approved = {
                approval.get("role")
                for approval in document.get("approvals", [])
                if isinstance(approval, dict)
                and approval.get("decision") == "APPROVE"
                and approval.get("approval_id")
                and approval.get("approver")
                and approval.get("authentication") == contract.get("approval_authentication")
                and approval.get("release_commit") == manifest.get("commit")
                and approval.get("artifact_digests") == artifact_digests
                and _valid_approval_time(approval.get("approved_at"), now)
            }
            missing_approvals = set(gate.get("approval_roles", [])) - approved
            if missing_approvals:
                gate_errors.append("missing approvals: " + ", ".join(sorted(missing_approvals)))
        gate_results.append({"id": gate.get("id"), "status": "PASS" if not gate_errors else "FAIL"})
        errors.extend(f"{gate.get('id')}: {error}" for error in gate_errors)

    return {
        "schemaVersion": "1.0",
        "releaseId": manifest.get("releaseId"),
        "commit": manifest.get("commit"),
        "artifactDigests": artifact_digests,
        "environment": environment,
        "evaluatedAt": now.isoformat().replace("+00:00", "Z"),
        "status": "PASS" if not errors else "FAIL",
        "gates": gate_results,
        "errors": errors,
    }


def _valid_approval_time(value: Any, now: datetime) -> bool:
    try:
        approved_at = parse_time(value)
        return approved_at <= now + timedelta(minutes=5)
    except (TypeError, ValueError):
        return False


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pack", type=Path, required=True)
    parser.add_argument("--gates", type=Path, required=True)
    parser.add_argument("--environment", choices=["production"], required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        gates = yaml.safe_load(args.gates.read_text(encoding="utf-8"))
        result = evaluate(args.pack, gates, args.environment)
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        return 0 if result["status"] == "PASS" else 1
    except (OSError, ValueError, KeyError, json.JSONDecodeError, yaml.YAMLError) as error:
        print(f"release gate evaluation failed: {error}")
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
