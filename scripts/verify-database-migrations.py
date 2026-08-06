#!/usr/bin/env python3
"""Verify globally versioned Flyway migrations against the reviewed checksum manifest."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
MIGRATION_GLOB = "backend/*/src/main/resources/db/migration/V*__*.sql"
MANIFEST = ROOT / "infrastructure" / "postgres" / "migration-checksums.json"
NAME = re.compile(r"^V(?P<version>[0-9]+(?:\.[0-9]+)*)__[a-z0-9_]+\.sql$")


def normalized_sha256(path: Path) -> str:
    text = path.read_text(encoding="utf-8-sig").replace("\r\n", "\n").replace("\r", "\n")
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def version_key(version: str) -> tuple[int, ...]:
    return tuple(int(part) for part in version.split("."))


def inventory(root: Path = ROOT) -> list[dict[str, str]]:
    records: list[dict[str, str]] = []
    versions: dict[str, Path] = {}
    for path in sorted(root.glob(MIGRATION_GLOB)):
        match = NAME.fullmatch(path.name)
        if not match:
            raise ValueError(f"invalid Flyway migration name: {path.relative_to(root).as_posix()}")
        version = match.group("version")
        if version in versions:
            first = versions[version].relative_to(root).as_posix()
            second = path.relative_to(root).as_posix()
            raise ValueError(f"duplicate Flyway version V{version}: {first}, {second}")
        versions[version] = path
        records.append(
            {
                "version": version,
                "path": path.relative_to(root).as_posix(),
                "sha256": normalized_sha256(path),
            }
        )
    if not records:
        raise ValueError("no Flyway migrations found")
    return sorted(records, key=lambda record: (version_key(record["version"]), record["path"]))


def render_manifest(records: list[dict[str, str]]) -> str:
    return json.dumps(
        {
            "schema": "minduel-flyway-checksums/v1",
            "normalization": "UTF-8 without BOM; CRLF and CR normalized to LF",
            "migrations": records,
        },
        indent=2,
    ) + "\n"


def verify(records: list[dict[str, str]], manifest_path: Path = MANIFEST) -> None:
    if not manifest_path.is_file():
        raise ValueError(f"missing reviewed migration checksum manifest: {manifest_path}")
    expected = json.loads(manifest_path.read_text(encoding="utf-8"))
    if expected.get("schema") != "minduel-flyway-checksums/v1":
        raise ValueError("unsupported migration checksum manifest schema")
    committed = expected.get("migrations")
    if committed != records:
        committed_by_path = {item["path"]: item for item in committed or []}
        actual_by_path = {item["path"]: item for item in records}
        details: list[str] = []
        for path in sorted(committed_by_path.keys() | actual_by_path.keys()):
            before, after = committed_by_path.get(path), actual_by_path.get(path)
            if before is None:
                details.append(f"unreviewed migration: {path}")
            elif after is None:
                details.append(f"missing migration: {path}")
            elif before != after:
                details.append(f"version/checksum changed: {path}")
        raise ValueError("migration manifest mismatch:\n  " + "\n  ".join(details))


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--write-manifest",
        action="store_true",
        help="rewrite the reviewed manifest after intentionally adding a new migration",
    )
    arguments = parser.parse_args(argv)
    try:
        records = inventory()
        if arguments.write_manifest:
            MANIFEST.write_text(render_manifest(records), encoding="utf-8", newline="\n")
            print(f"wrote {len(records)} migration checksums to {MANIFEST.relative_to(ROOT)}")
        else:
            verify(records)
            print(f"verified {len(records)} unique globally versioned migration checksums")
        return 0
    except (OSError, ValueError, json.JSONDecodeError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
