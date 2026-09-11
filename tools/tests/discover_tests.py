#!/usr/bin/env python3
"""Discover Minduel tests and emit stable catalogue IDs (helper for test-catalogue.yaml)."""

from __future__ import annotations

import hashlib
import re
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SKIP = {
    "node_modules",
    "target",
    "__pycache__",
    "build",
    ".gradle",
    "dist",
    "playwright-report",
    "test-results",
}


def stable_id(kind: str, rel: str) -> str:
    digest = hashlib.sha1(rel.encode("utf-8")).hexdigest()[:8].upper()
    slug = re.sub(r"[^A-Za-z0-9]+", "-", Path(rel).stem).strip("-").upper()
    slug = slug[:40] if len(slug) > 40 else slug
    return f"TST-{kind[:3].upper()}-{slug}-{digest}"


def classify(path: Path, rel: str) -> str:
    name = path.name
    lower = rel.lower()
    if "mutation" in lower or "pitest" in lower:
        return "mutation"
    if "property" in lower or "jqwik" in lower or "quickcheck" in lower:
        return "property"
    if "e2e" in lower or name.endswith(".spec.ts"):
        return "e2e"
    if "contract" in lower:
        return "contract"
    if "security" in lower or "dast" in lower or "owasp" in lower:
        return "security"
    if "performance" in lower or "load" in lower or "k6" in lower:
        return "performance"
    if "resilience" in lower or "chaos" in lower or "failover" in lower:
        return "resilience"
    if "operational" in lower or "synthetic" in lower or "observability" in lower:
        return "operational"
    if "Integration" in name or name.endswith("IT.java") or "integration" in lower:
        return "integration"
    if name.endswith((".test.ts", ".test.tsx", ".spec.ts")):
        return "ui"
    return "unit"


def discover() -> list[tuple[str, str, str]]:
    roots = [
        ROOT / "backend",
        ROOT / "tests",
        ROOT / "tools",
        ROOT / "admin-web" / "src",
        ROOT / "infrastructure" / "observability" / "tests",
    ]
    rows: list[tuple[str, str, str]] = []
    seen: set[str] = set()
    for base in roots:
        if not base.exists():
            continue
        for path in base.rglob("*"):
            if not path.is_file():
                continue
            if any(part in SKIP for part in path.parts):
                continue
            name = path.name
            ok = (
                name.endswith("Test.java")
                or name.endswith("Tests.java")
                or name.endswith("IT.java")
                or (name.startswith("test_") and name.endswith(".py"))
                or name.endswith(".spec.ts")
                or name.endswith(".test.ts")
                or name.endswith(".test.tsx")
            )
            if not ok:
                continue
            rel = path.relative_to(ROOT).as_posix()
            if rel in seen:
                continue
            seen.add(rel)
            kind = classify(path, rel)
            tid = stable_id(kind, rel)
            rows.append((tid, kind, rel))
    rows.sort(key=lambda r: r[2])
    return rows


if __name__ == "__main__":
    rows = discover()
    print(f"discovered={len(rows)}")
    print(Counter(k for _, k, _ in rows))
