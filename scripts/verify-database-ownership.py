#!/usr/bin/env python3
"""Map each Flyway-created table to one module and reject foreign repository ownership."""
from __future__ import annotations
import argparse, re
from collections import defaultdict
from pathlib import Path

CREATE_TABLE = re.compile(r"CREATE\s+TABLE(?:\s+IF\s+NOT\s+EXISTS)?\s+minduel\.([a-z][a-z0-9_]*)", re.I)
TABLE_REFERENCE = re.compile(r"(?:@Table\s*\([^)]*name\s*=\s*\"|minduel\.)([a-z][a-z0-9_]*)", re.I)


def ownership(root: Path) -> tuple[dict[str, str], list[str]]:
    owners, errors = {}, []
    for migration in root.glob("backend/*/src/main/resources/db/migration/*.sql"):
        module = migration.parts[migration.parts.index("backend") + 1]
        for table in CREATE_TABLE.findall(migration.read_text(encoding="utf-8", errors="replace")):
            table = table.lower()
            if table in owners and owners[table] != module:
                errors.append(f"table has multiple migration owners: {table}: {owners[table]}, {module}")
            owners[table] = module
    if not owners:
        errors.append("no Flyway-created tables found")
    return owners, errors


def verify(root: Path) -> list[str]:
    owners, errors = ownership(root)
    repositories: dict[str, set[str]] = defaultdict(set)
    for source in root.glob("backend/*/src/main/java/**/*Repository*.java"):
        module = source.parts[source.parts.index("backend") + 1]
        text = source.read_text(encoding="utf-8", errors="replace")
        for table in TABLE_REFERENCE.findall(text):
            repositories[table.lower()].add(module)
    for table, modules in sorted(repositories.items()):
        owner = owners.get(table)
        if owner is None:
            errors.append(f"repository references a table absent from Flyway ownership: {table}")
        for module in modules:
            if owner is not None and module != owner:
                errors.append(f"cross-module repository ownership: {module} -> {table} (owner {owner})")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    args = parser.parse_args()
    errors = verify(args.root.resolve())
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
