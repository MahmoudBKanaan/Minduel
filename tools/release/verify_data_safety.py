#!/usr/bin/env python3
"""Compare the Play Data Safety declaration with inventory and vendor processing."""

from __future__ import annotations

import argparse
from pathlib import Path
from typing import Any
import yaml


def load(path: Path) -> Any:
    with path.open(encoding="utf-8") as stream:
        return yaml.safe_load(stream)


def validate(declaration: dict, inventory: dict, vendors: dict, require_approved: bool = True) -> list[str]:
    errors: list[str] = []
    declared = set(declaration.get("categories") or [])
    inventory_rows = inventory.get("data_safety_categories") or []
    inventoried = {row.get("category") for row in inventory_rows if isinstance(row, dict)}
    vendor_rows = vendors.get("vendors") or []
    processed = {
        category
        for vendor in vendor_rows
        if isinstance(vendor, dict)
        for category in vendor.get("data_safety_categories") or []
    }
    if declared != inventoried | processed:
        missing = (inventoried | processed) - declared
        extra = declared - (inventoried | processed)
        if missing:
            errors.append("Data Safety declaration missing categories: " + ", ".join(sorted(missing)))
        if extra:
            errors.append("Data Safety declaration has undeclared inventory provenance: " + ", ".join(sorted(extra)))
    known_processors = {vendor.get("key") for vendor in vendor_rows if isinstance(vendor, dict)}
    for row in inventory_rows:
        for processor in row.get("processors") or []:
            if processor not in known_processors:
                errors.append(f"inventory processor absent from vendor manifest: {processor}")
    if require_approved:
        approval = declaration.get("approval") or {}
        if declaration.get("status") != "APPROVED" or not approval.get("legal_privacy") or not approval.get("release_commit"):
            errors.append("Data Safety declaration is not approved for a release commit")
        if vendors.get("status") != "APPROVED":
            errors.append("vendor manifest is not approved")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--declaration", type=Path, default=Path("config/privacy/data-safety.yaml"))
    parser.add_argument("--inventory", type=Path, default=Path("docs/privacy/data-inventory.yaml"))
    parser.add_argument("--vendors", type=Path, default=Path("config/privacy/vendor-manifest.yaml"))
    parser.add_argument("--allow-draft", action="store_true")
    args = parser.parse_args()
    errors = validate(load(args.declaration), load(args.inventory), load(args.vendors), not args.allow_draft)
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
