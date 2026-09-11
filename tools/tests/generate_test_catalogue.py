#!/usr/bin/env python3
"""Generate minduel/tests/test-catalogue.yaml from discovered tests."""

from __future__ import annotations

from pathlib import Path

import yaml

from discover_tests import ROOT, discover

# Heuristic requirement linkage for release-scope mapping validation.
KIND_REQUIREMENTS = {
    "unit": ["FR-060", "NFR-016", "BR-047"],
    "integration": ["FR-014", "BR-001", "NFR-009"],
    "contract": ["FR-002", "FR-022", "NFR-016"],
    "ui": ["FR-001", "FR-058", "NFR-016"],
    "e2e": ["FR-019", "FR-033", "D-017"],
    "security": ["D-028", "NFR-016", "NFR-028"],
    "performance": ["NFR-032", "D-032"],
    "resilience": ["D-031", "BR-054"],
    "operational": ["NFR-016", "NFR-037"],
    "mutation": ["NFR-009", "BR-034"],
    "property": ["BR-018", "BR-031"],
}

PATH_HINTS = [
    ("safety", ["FR-040", "FR-041", "FR-046", "BR-005", "BR-006"]),
    ("battle", ["FR-020", "FR-022", "FR-025", "BR-012", "BR-034", "D-010"]),
    ("matchmaking", ["FR-012", "FR-013", "FR-014", "BR-002", "BR-010"]),
    ("assessment", ["FR-006", "FR-007", "D-005", "D-006"]),
    ("privacy", ["FR-050", "FR-051", "PRIV-001", "D-036"]),
    ("progression", ["FR-035", "FR-036", "BR-031", "BR-033", "D-015"]),
    ("identity", ["FR-002", "FR-003", "D-002", "D-003"]),
    ("consent", ["FR-003", "PRIV-002"]),
    ("profile", ["FR-004", "FR-005", "BR-008"]),
    ("catalogue", ["FR-045", "BR-013", "D-023"]),
    ("media", ["FR-016", "D-019", "BR-037"]),
    ("websocket", ["FR-029", "D-018"]),
    ("observability", ["NFR-016", "NFR-037"]),
]


def requirements_for(kind: str, path: str) -> list[str]:
    reqs: list[str] = []
    reqs.extend(KIND_REQUIREMENTS.get(kind, []))
    lower = path.lower()
    for hint, ids in PATH_HINTS:
        if hint in lower:
            reqs.extend(ids)
    # stable unique
    seen: set[str] = set()
    out: list[str] = []
    for r in reqs:
        if r not in seen:
            seen.add(r)
            out.append(r)
    return out[:8]


def main() -> None:
    rows = discover()
    catalogue = {
        "schema_version": "1.0",
        "knowledge_base_version": "2.0",
        "control_id": "MINDUEL-TEST-CATALOGUE",
        "description": (
            "Stable IDs for unit, property, mutation, integration, contract, UI, E2E, "
            "security, performance, resilience and operational tests (ticket 2165)."
        ),
        "id_scheme": "TST-<KIND3>-<SLUG>-<SHA1-8>",
        "kinds": [
            "unit",
            "property",
            "mutation",
            "integration",
            "contract",
            "ui",
            "e2e",
            "security",
            "performance",
            "resilience",
            "operational",
        ],
        "manual_evidence": [
            {
                "id": "MANUAL-EVIDENCE-PLACEHOLDER",
                "title": "Approved manual evidence slot",
                "status": "template",
                "requirements": [],
                "approver_role": "QA Lead",
                "note": "Use only with written approval and evidence path in release package.",
            }
        ],
        "tests": [
            {
                "id": tid,
                "kind": kind,
                "path": path,
                "executable": True,
                "requirements": requirements_for(kind, path),
            }
            for tid, kind, path in rows
        ],
        "stats": {
            "total": len(rows),
            "by_kind": {},
        },
    }
    by_kind: dict[str, int] = {}
    for _, kind, _ in rows:
        by_kind[kind] = by_kind.get(kind, 0) + 1
    catalogue["stats"]["by_kind"] = dict(sorted(by_kind.items()))

    out = ROOT / "tests" / "test-catalogue.yaml"
    out.parent.mkdir(parents=True, exist_ok=True)
    with out.open("w", encoding="utf-8") as fh:
        yaml.safe_dump(
            catalogue,
            fh,
            sort_keys=False,
            allow_unicode=True,
            width=120,
            default_flow_style=False,
        )
    print(f"wrote {out} tests={len(rows)}")


if __name__ == "__main__":
    main()
