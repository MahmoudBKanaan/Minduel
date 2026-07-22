#!/usr/bin/env python3
"""Fail-closed release gate for normalized static, dynamic and penetration findings."""
from __future__ import annotations

import argparse
import json
from pathlib import Path

SEVERITIES = {"INFO", "LOW", "MEDIUM", "HIGH", "CRITICAL"}
EXPLOITABILITY = {"EXPLOITABLE", "NOT_EXPLOITABLE", "UNKNOWN"}


def evaluate(document: dict) -> dict:
    findings = document.get("findings")
    if not isinstance(findings, list):
        raise ValueError("findings must be a list")
    blocking: list[str] = []
    seen: set[str] = set()
    for finding in findings:
        finding_id = finding.get("id")
        severity = finding.get("severity")
        exploitability = finding.get("exploitability", "UNKNOWN")
        if not isinstance(finding_id, str) or not finding_id or finding_id in seen:
            raise ValueError("finding IDs must be unique non-empty strings")
        seen.add(finding_id)
        if severity not in SEVERITIES or exploitability not in EXPLOITABILITY:
            raise ValueError(f"invalid classification for {finding_id}")
        if severity not in {"HIGH", "CRITICAL"} or exploitability == "NOT_EXPLOITABLE":
            continue
        blocking.append(finding_id)
    return {
        "schemaVersion": "1.0",
        "outcome": "FAIL" if blocking else "PASS",
        "findingCount": len(findings),
        "blockingFindingIds": sorted(blocking),
    }
def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("input", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = evaluate(json.loads(args.input.read_text(encoding="utf-8")))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    return 0 if result["outcome"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
