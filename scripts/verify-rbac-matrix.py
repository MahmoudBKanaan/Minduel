#!/usr/bin/env python3
"""Require explicit allow/deny tests for every endpoint and role."""
from __future__ import annotations
import argparse
import re
from pathlib import Path
import yaml

METHODS = {"get", "post", "put", "patch", "delete"}


def endpoints(openapi: Path) -> set[str]:
    document = yaml.safe_load(openapi.read_text(encoding="utf-8"))
    result = set()
    for path, item in document.get("paths", {}).items():
        for method, operation in item.items():
            if method in METHODS and isinstance(operation, dict):
                result.add(operation.get("operationId") or f"{method.upper()} {path}")
    return result


def admin_endpoints(root: Path) -> set[str]:
    result = set()
    candidates = list(root.glob("backend/administration/src/main/java/**/*Controller.java"))
    candidates += list(root.glob("backend/*/src/main/java/**/*Admin*Controller.java"))
    mapping = re.compile(
        r"@(Get|Post|Put|Patch|Delete)Mapping(?:\([^)]*\))?\s+"
        r"public\s+[^{;]+?\s+([a-zA-Z][a-zA-Z0-9_]*)\s*\(",
        re.S,
    )
    for controller in candidates:
        for method, function in mapping.findall(controller.read_text(encoding="utf-8", errors="replace")):
            result.add(f"ADMIN:{controller.stem}#{method.upper()}:{function}")
    return result


def verify(root: Path, matrix_path: Path, openapi: Path) -> list[str]:
    matrix = yaml.safe_load(matrix_path.read_text(encoding="utf-8"))
    roles = set(matrix.get("roles", []))
    rows = matrix.get("endpoints", [])
    errors, mapped = [], set()
    for row in rows:
        operation = row.get("operation_id")
        mapped.add(operation)
        decisions = row.get("roles", {})
        for role in roles:
            decision = decisions.get(role)
            if not isinstance(decision, dict) or decision.get("decision") not in {"ALLOW", "DENY"}:
                errors.append(f"RBAC decision missing: {operation}/{role}")
                continue
            test = decision.get("test")
            if not test or not (root / test).is_file():
                errors.append(f"RBAC test missing: {operation}/{role}")
    declared = endpoints(openapi) | admin_endpoints(root)
    errors.extend(f"endpoint absent from RBAC matrix: {operation}" for operation in sorted(declared - mapped))
    errors.extend(f"RBAC matrix has unknown endpoint: {operation}" for operation in sorted(mapped - declared))
    if not roles:
        errors.append("RBAC matrix has no roles")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--matrix", type=Path, default=Path("config/security/rbac-matrix.yaml"))
    parser.add_argument("--openapi", type=Path, default=Path("contracts/openapi/minduel-v1.yaml"))
    args = parser.parse_args()
    try:
        errors = verify(args.root.resolve(), args.matrix, args.openapi)
    except (OSError, yaml.YAMLError) as error:
        print(f"RBAC matrix verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
