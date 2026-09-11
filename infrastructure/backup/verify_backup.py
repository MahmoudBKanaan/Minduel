#!/usr/bin/env python3
"""Verify Cloud SQL backup/PITR evidence and emit JSON plus Prometheus metrics."""

from __future__ import annotations

import argparse
from dataclasses import asdict, dataclass
from datetime import datetime, timezone
import json
from pathlib import Path
import statistics
import subprocess
from typing import Any


@dataclass(frozen=True)
class Verification:
    completed: bool
    age_seconds: float
    encrypted: bool
    size_bytes: int
    size_anomaly: bool
    restore_point_available: bool

    @property
    def passed(self) -> bool:
        return (
            self.completed
            and self.encrypted
            and not self.size_anomaly
            and self.restore_point_available
        )


def parse_utc(value: str) -> datetime:
    parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    if parsed.tzinfo is None or parsed.utcoffset() != timezone.utc.utcoffset(parsed):
        raise ValueError("timestamp must be UTC")
    return parsed


def verify(
    backup: dict[str, Any],
    *,
    now: datetime,
    max_age_seconds: int,
    previous_sizes: list[int],
    anomaly_ratio: float,
) -> Verification:
    completed = backup.get("status") == "SUCCESSFUL"
    finished = parse_utc(str(backup["endTime"]))
    age_seconds = max(0.0, (now - finished).total_seconds())
    size_bytes = int(backup.get("sizeBytes", 0))
    median = statistics.median(previous_sizes) if previous_sizes else size_bytes
    size_anomaly = (
        size_bytes <= 0
        or (median > 0 and (size_bytes < median / anomaly_ratio or size_bytes > median * anomaly_ratio))
    )
    encrypted = bool(backup.get("kmsKeyName")) and backup.get("encryptionStatus") == "ENCRYPTED"
    restore_point_available = (
        bool(backup.get("id"))
        and age_seconds <= max_age_seconds
        and bool(backup.get("pointInTimeRecoveryEnabled"))
        and int(backup.get("transactionLogRetentionDays", 0)) >= 7
    )
    return Verification(
        completed=completed and age_seconds <= max_age_seconds,
        age_seconds=age_seconds,
        encrypted=encrypted,
        size_bytes=size_bytes,
        size_anomaly=size_anomaly,
        restore_point_available=restore_point_available,
    )


def prometheus(result: Verification) -> str:
    values = {
        "minduel_backup_verification_success": int(result.passed),
        "minduel_backup_age_seconds": result.age_seconds,
        "minduel_backup_encrypted": int(result.encrypted),
        "minduel_backup_size_bytes": result.size_bytes,
        "minduel_backup_size_anomaly": int(result.size_anomaly),
        "minduel_backup_restore_point_available": int(result.restore_point_available),
    }
    return "\n".join(f"{name} {value}" for name, value in values.items()) + "\n"


def gcloud_backups(project: str, instance: str) -> list[dict[str, Any]]:
    list_command = [
        "gcloud", "sql", "backups", "list", f"--project={project}", f"--instance={instance}",
        "--format=json",
    ]
    completed = subprocess.run(list_command, check=True, capture_output=True, text=True)
    data = json.loads(completed.stdout)
    if not isinstance(data, list):
        raise RuntimeError("gcloud backup response must be a list")
    describe = subprocess.run(
        ["gcloud", "sql", "instances", "describe", instance, f"--project={project}", "--format=json"],
        check=True,
        capture_output=True,
        text=True,
    )
    instance_data = json.loads(describe.stdout)
    backup_configuration = (instance_data.get("settings", {}).get("backupConfiguration") or {})
    instance_kms = (instance_data.get("diskEncryptionConfiguration") or {}).get("kmsKeyName")
    enriched = []
    for row in data:
        item = dict(row)
        backup_kms = (row.get("diskEncryptionConfiguration") or {}).get("kmsKeyName")
        item["kmsKeyName"] = backup_kms or instance_kms
        item["encryptionStatus"] = "ENCRYPTED" if item["kmsKeyName"] else "UNENCRYPTED"
        item["pointInTimeRecoveryEnabled"] = bool(
            backup_configuration.get("pointInTimeRecoveryEnabled")
        )
        item["transactionLogRetentionDays"] = int(
            backup_configuration.get("transactionLogRetentionDays", 0)
        )
        enriched.append(item)
    return enriched


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--project", required=True)
    parser.add_argument("--instance", required=True)
    parser.add_argument("--max-age-minutes", type=int, default=1500)
    parser.add_argument("--size-anomaly-ratio", type=float, default=2.0)
    parser.add_argument("--input-json", type=Path)
    parser.add_argument("--report", required=True, type=Path)
    parser.add_argument("--metrics", required=True, type=Path)
    args = parser.parse_args()
    if args.max_age_minutes < 1 or args.max_age_minutes > 2880 or args.size_anomaly_ratio <= 1:
        raise SystemExit("unsafe verification thresholds")

    backups = (
        json.loads(args.input_json.read_text(encoding="utf-8"))
        if args.input_json
        else gcloud_backups(args.project, args.instance)
    )
    if not backups:
        raise SystemExit("no backup or restore point available")
    ordered = sorted(backups, key=lambda row: row.get("endTime", ""), reverse=True)
    result = verify(
        ordered[0],
        now=datetime.now(timezone.utc),
        max_age_seconds=args.max_age_minutes * 60,
        previous_sizes=[int(row.get("sizeBytes", 0)) for row in ordered[1:8] if row.get("sizeBytes")],
        anomaly_ratio=args.size_anomaly_ratio,
    )
    payload = {"schemaVersion": "1.0", "project": args.project, "instance": args.instance,
               "verification": asdict(result), "outcome": "PASS" if result.passed else "FAIL"}
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.metrics.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
    args.metrics.write_text(prometheus(result), encoding="utf-8")
    return 0 if result.passed else 1


if __name__ == "__main__":
    raise SystemExit(main())
