#!/usr/bin/env python3
"""Reconcile technical data surfaces and processors with the approved privacy inventory."""
from __future__ import annotations
import argparse, json, re
from pathlib import Path
import yaml

CREATE = re.compile(
    r"CREATE\s+TABLE(?:\s+IF\s+NOT\s+EXISTS)?\s+minduel\.([a-z][a-z0-9_]*)\s*\((.*?)\);",
    re.I | re.S,
)
COLUMN = re.compile(r"^\s*([a-z][a-z0-9_]*)\s+[a-z]", re.I)
LOG_FIELD = re.compile(r"\b(?:log|logger)\.(?:trace|debug|info|warn|error)\([^;\n]*?[\"']([a-z][a-z0-9_.-]+)[\"']", re.I)
METRIC_LABEL = re.compile(r"\.(?:tag|label)\(\s*[\"']([a-z][a-z0-9_.-]+)[\"']", re.I)


def database_columns(root: Path) -> set[str]:
    result = set()
    for migration in root.glob("backend/*/src/main/resources/db/migration/*.sql"):
        text = migration.read_text(encoding="utf-8", errors="replace")
        for table, body in CREATE.findall(text):
            for line in body.splitlines():
                match = COLUMN.match(line)
                if match and match.group(1).upper() not in {"CONSTRAINT", "PRIMARY", "FOREIGN", "UNIQUE", "CHECK"}:
                    result.add(f"{table.lower()}.{match.group(1).lower()}")
    return result


def event_fields(root: Path) -> set[str]:
    result = set()
    for schema in root.glob("contracts/websocket/**/*.schema.json"):
        document = json.loads(schema.read_text(encoding="utf-8"))
        properties = document.get("properties", {})
        if "allOf" in document:
            properties = document["allOf"][-1].get("properties", {})
        for field in properties:
            result.add(f"{schema.relative_to(root).as_posix()}#{field}")
    return result


def observed_telemetry(root: Path) -> tuple[set[str], set[str]]:
    logs, metrics = set(), set()
    for source in root.glob("backend/*/src/main/java/**/*.java"):
        text = source.read_text(encoding="utf-8", errors="replace")
        logs.update(LOG_FIELD.findall(text))
        metrics.update(METRIC_LABEL.findall(text))
    return logs, metrics


def verify(root: Path, inventory_path: Path, vendors_path: Path) -> list[str]:
    inventory = yaml.safe_load(inventory_path.read_text(encoding="utf-8"))
    vendors = yaml.safe_load(vendors_path.read_text(encoding="utf-8"))
    technical = inventory.get("technical_assets", {})
    approved_columns = set(technical.get("database_columns", []))
    approved_events = set(technical.get("event_fields", []))
    approved_logs = set(technical.get("log_fields", []))
    approved_metrics = set(technical.get("metric_labels", []))
    actual_columns = database_columns(root)
    actual_events = event_fields(root)
    actual_logs, actual_metrics = observed_telemetry(root)
    errors = []
    for value in sorted(actual_columns - approved_columns):
        errors.append(f"database column absent from privacy inventory: {value}")
    for value in sorted(approved_columns - actual_columns):
        errors.append(f"stale database column in privacy inventory: {value}")
    for value in sorted(actual_events - approved_events):
        errors.append(f"event field absent from privacy inventory: {value}")
    for value in sorted(approved_events - actual_events):
        errors.append(f"stale event field in privacy inventory: {value}")
    for value in sorted(actual_logs - approved_logs):
        errors.append(f"log field absent from privacy inventory: {value}")
    for value in sorted(actual_metrics - approved_metrics):
        errors.append(f"metric label absent from privacy inventory: {value}")

    vendor_keys = {vendor.get("key") for vendor in vendors.get("vendors", [])}
    categories = {row.get("category"): row for row in inventory.get("data_safety_categories", [])}
    for category, row in categories.items():
        for processor in row.get("processors", []):
            if processor not in vendor_keys:
                errors.append(f"inventory processor absent from vendor configuration: {category}/{processor}")
    declared_categories = {
        category
        for vendor in vendors.get("vendors", [])
        for category in vendor.get("data_safety_categories", [])
    }
    for category in sorted(declared_categories - categories.keys()):
        errors.append(f"vendor category absent from privacy inventory: {category}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--inventory", type=Path, default=Path("docs/privacy/data-inventory.yaml"))
    parser.add_argument("--vendors", type=Path, default=Path("config/privacy/vendor-manifest.yaml"))
    args = parser.parse_args()
    try:
        errors = verify(args.root.resolve(), args.inventory, args.vendors)
    except (OSError, ValueError, json.JSONDecodeError, yaml.YAMLError) as error:
        print(f"privacy inventory verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
