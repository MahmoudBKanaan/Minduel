#!/usr/bin/env python3
"""Fail-closed validation of release evidence, defects, approvals and store metadata."""
from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

import yaml

try:
    from .validate_release_gates import load_manifest, validate_release_gates
    from . import block_accessibility_localisation_release as a11y_block
except ImportError:
    from validate_release_gates import load_manifest, validate_release_gates
    import block_accessibility_localisation_release as a11y_block

REQUIRED_APPROVAL_ROLES = {"Product", "Engineering", "Security", "PrivacyLegal", "TrustSafety", "Operations", "ReleaseAuthority"}


def load(path: Path) -> Any:
    with path.open(encoding="utf-8") as stream:
        return yaml.safe_load(stream)


def validate(gates: dict, defects: dict, approvals: dict, store: dict, root: Path, commit: str) -> list[str]:
    errors = validate_release_gates(gates, require_ready=True)
    for gate in gates.get("gates", []):
        for value in gate.get("evidence_paths", []):
            candidate = (root / value).resolve()
            if root.resolve() not in candidate.parents or not candidate.is_file():
                errors.append(f"missing or unsafe evidence path: {value}")
    if defects.get("release_commit") != commit or defects.get("status") != "READY":
        errors.append("defect register is not READY for this commit")
    unresolved = defects.get("unresolved", {})
    if unresolved.get("critical") != 0 or unresolved.get("high") != 0:
        errors.append("critical/high defects remain unresolved")
    rows = approvals.get("approvals", [])
    approved_roles = {row.get("role") for row in rows if row.get("decision") == "APPROVE" and row.get("release_commit") == commit and row.get("approver")}
    missing = REQUIRED_APPROVAL_ROLES - approved_roles
    if missing:
        errors.append("missing approvals: " + ", ".join(sorted(missing)))
    required_store = ("package_name", "version_code", "privacy_policy_url", "data_safety_evidence", "ugc_moderation_evidence", "content_rating_evidence", "signing_evidence")
    if store.get("status") != "READY" or store.get("release_commit") != commit or any(not store.get(key) for key in required_store):
        errors.append("store metadata is incomplete or belongs to another commit")
    rollout = store.get("staged_rollout_percent")
    if not isinstance(rollout, int) or not 1 <= rollout <= 20:
        errors.append("initial staged rollout must be between 1 and 20 percent")
    # Ticket 2358 — hard block on a11y / localisation criticals
    errors.extend(a11y_block.evaluate(root))
    return errors


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--gates", type=Path, required=True)
    parser.add_argument("--defects", type=Path, required=True)
    parser.add_argument("--approvals", type=Path, required=True)
    parser.add_argument("--store", type=Path, required=True)
    parser.add_argument("--root", type=Path, required=True)
    parser.add_argument("--commit", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    errors = validate(load_manifest(args.gates), load(args.defects), load(args.approvals), load(args.store), args.root, args.commit)
    result = {"schemaVersion": "1.0", "releaseCommit": args.commit, "outcome": "FAIL" if errors else "PASS", "errors": errors}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
