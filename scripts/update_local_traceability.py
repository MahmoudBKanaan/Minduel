#!/usr/bin/env python3
"""Generate a fail-closed local-readiness overlay for every requirement and catalogued test."""
from __future__ import annotations

from datetime import datetime, timezone
import json
from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "docs/traceability/local-readiness-status.json"


def main() -> int:
    register = yaml.safe_load((ROOT / "docs/traceability/requirements.yaml").read_text(encoding="utf-8"))
    catalogue = yaml.safe_load((ROOT / "tests/test-catalogue.yaml").read_text(encoding="utf-8"))
    requirements = []
    for row in register["requirements"]:
        evidenced = row.get("release_status") in {"verified", "released"} and bool(row.get("evidence"))
        requirements.append(
            {
                "id": row["id"],
                "scopeDisposition": "LOCAL",
                "localStatus": "IMPLEMENTED_EVIDENCED" if evidenced else "BLOCKED_UNVERIFIED",
                "sourceStatus": row.get("release_status"),
                "evidence": row.get("evidence", []),
                "testIds": row.get("test_ids", []),
            }
        )
    tests = []
    for row in catalogue.get("tests", []):
        path = ROOT / str(row.get("path", ""))
        implemented = bool(row.get("executable")) and path.is_file()
        tests.append(
            {
                "id": row["id"],
                "scopeDisposition": "LOCAL",
                "localStatus": "IMPLEMENTED_NOT_EVIDENCED" if implemented else "BLOCKED_MISSING_OR_NONEXECUTABLE",
                "path": row.get("path"),
                "requirements": row.get("requirements", []),
            }
        )
    payload = {
        "schemaVersion": "1.0",
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "policy": {
            "failClosed": True,
            "productionOnlyRequiresExplicitClassification": True,
            "note": "No requirement or test is inferred production-only. Missing direct evidence remains blocked.",
        },
        "summary": {
            "requirements": len(requirements),
            "requirementsImplementedEvidenced": sum(
                row["localStatus"] == "IMPLEMENTED_EVIDENCED" for row in requirements
            ),
            "requirementsBlocked": sum(row["localStatus"].startswith("BLOCKED") for row in requirements),
            "tests": len(tests),
            "testsImplementedNotEvidenced": sum(
                row["localStatus"] == "IMPLEMENTED_NOT_EVIDENCED" for row in tests
            ),
            "testsBlocked": sum(row["localStatus"].startswith("BLOCKED") for row in tests),
            "productionOnly": 0,
        },
        "acceptanceBlockers": [
            "authoritative admin workflow acceptance fails",
            "readiness remains UP during Redis outage",
            "readiness remains UP during LiveKit outage",
            "two-device participant acceptance has not run",
            "the latest local-readiness evidence bundle is incomplete",
        ],
        "requirements": requirements,
        "tests": tests,
    }
    OUTPUT.write_text(json.dumps(payload, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(json.dumps(payload["summary"], sort_keys=True))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
