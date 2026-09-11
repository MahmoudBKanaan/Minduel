#!/usr/bin/env python3
"""Fail-closed PostgreSQL post-restore integrity verification."""

from __future__ import annotations

import argparse
import json
from pathlib import Path
import subprocess


CHECKS = {
    "foreign_keys": """
        SELECT count(*) FROM pg_constraint
        WHERE contype = 'f' AND connamespace = 'minduel'::regnamespace AND NOT convalidated
    """,
    "result_integrity": """
        SELECT count(*) FROM (
          SELECT battle_id FROM minduel.battle_result GROUP BY battle_id HAVING count(*) > 1
          UNION ALL
          SELECT battle_id FROM minduel.experience_award GROUP BY battle_id, account_id HAVING count(*) > 1
        ) violations
    """,
    "consent_history": """
        SELECT count(*) FROM minduel.consent_record
        WHERE evidence_json IS NULL OR recorded_at IS NULL
    """,
    "moderation_audit": """
        SELECT count(*) FROM minduel.moderation_action
        WHERE actor_id IS NULL OR reason_code IS NULL OR created_at IS NULL
    """,
    "deletion_tombstones": """
        SELECT count(*) FROM minduel.deletion_tombstone
        WHERE account_hash IS NULL OR octet_length(account_hash) NOT BETWEEN 16 AND 64
    """,
}


def psql_value(database_url: str, sql: str) -> str:
    completed = subprocess.run(
        ["psql", database_url, "--no-psqlrc", "--tuples-only", "--no-align",
         "--set", "ON_ERROR_STOP=1", "--command", sql],
        check=True,
        capture_output=True,
        text=True,
    )
    return completed.stdout.strip()


def psql_scalar(database_url: str, sql: str) -> int:
    return int(psql_value(database_url, sql))


def schema_version(database_url: str) -> str:
    schema = psql_value(
        database_url,
        "SELECT schemaname FROM pg_tables WHERE tablename='flyway_schema_history' "
        "AND schemaname IN ('minduel','public') ORDER BY (schemaname='minduel') DESC LIMIT 1",
    )
    if schema not in {"minduel", "public"}:
        raise RuntimeError("Flyway schema history is absent")
    return psql_value(
        database_url,
        f'SELECT version FROM "{schema}".flyway_schema_history '
        "WHERE success ORDER BY installed_rank DESC LIMIT 1",
    )


def row_counts(database_url: str, baseline: dict[str, dict[str, int]]) -> tuple[dict[str, int], list[str]]:
    observed: dict[str, int] = {}
    errors: list[str] = []
    for table, bounds in baseline.items():
        if not table.replace("_", "").isalnum():
            errors.append(f"unsafe table name: {table}")
            continue
        count = psql_scalar(database_url, f'SELECT count(*) FROM minduel."{table}"')
        observed[table] = count
        if count < int(bounds["minimum"]) or count > int(bounds["maximum"]):
            errors.append(f"row count outside approved range: {table}={count}")
    return observed, errors


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--database-url", required=True)
    parser.add_argument("--restore-evidence-dir", required=True, type=Path)
    parser.add_argument("--row-count-baseline", required=True, type=Path)
    parser.add_argument("--expected-schema-version", required=True)
    parser.add_argument("--report", required=True, type=Path)
    args = parser.parse_args()
    required_markers = (
        "NETWORK_ACCESS_DISABLED",
        "DATABASE_RESTORED_CHECKSUM_VALID",
        "DELETION_TOMBSTONES_REPLAYED",
    )
    errors = [
        f"missing restore gate marker: {marker}"
        for marker in required_markers
        if not (args.restore_evidence_dir / marker).is_file()
    ]
    results: dict[str, int] = {}
    observed_schema_version = schema_version(args.database_url)
    if observed_schema_version != args.expected_schema_version:
        errors.append(
            f"schema version mismatch: {observed_schema_version} != {args.expected_schema_version}"
        )
    for name, query in CHECKS.items():
        value = psql_scalar(args.database_url, query)
        results[name] = value
        if value != 0:
            errors.append(f"{name} violations: {value}")
    baseline = json.loads(args.row_count_baseline.read_text(encoding="utf-8"))
    counts, count_errors = row_counts(args.database_url, baseline)
    errors.extend(count_errors)
    payload = {
        "schemaVersion": "1.0",
        "databaseSchemaVersion": observed_schema_version,
        "checks": results,
        "rowCounts": counts,
        "errors": errors,
        "outcome": "FAIL" if errors else "PASS",
    }
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
    if not errors:
        (args.restore_evidence_dir / "POST_RESTORE_VERIFIED").touch()
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
