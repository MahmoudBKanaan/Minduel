#!/usr/bin/env python3
"""Flaky-test recorder and release gate evaluator (ticket 2175 / KB NFR-033 §31.2).

Records suite run outcomes and fails release evaluation when:
  - any critical (or release-gate) test is quarantined, or
  - required-suite flake rate is >= 0.5% (0.005).

Does not execute product tests.
"""

from __future__ import annotations

import argparse
import json
import sys
from dataclasses import asdict, dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

try:
    import yaml
except ImportError:  # pragma: no cover
    yaml = None

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_HISTORY = ROOT / "tests" / "suites" / "flake-history.jsonl"
DEFAULT_QUARANTINE = ROOT / "tests" / "suites" / "quarantine.yaml"
MAX_FLAKE_RATE = 0.005


@dataclass
class TestRunRecord:
    """One execution of a named test within a suite run."""

    test_id: str
    suite_id: str
    outcome: str  # pass | fail | flaky | skipped | error
    critical: bool = False
    required_suite: bool = True
    duration_ms: int = 0
    attempt: int = 1
    retries: int = 0

    def __post_init__(self) -> None:
        allowed = {"pass", "fail", "flaky", "skipped", "error"}
        if self.outcome not in allowed:
            raise ValueError(f"outcome must be one of {sorted(allowed)}, got {self.outcome!r}")
        if self.retries < 0 or self.attempt < 1:
            raise ValueError("attempt must be >=1 and retries >=0")
        # A test that passed only after retry is flaky for reliability accounting.
        if self.outcome == "pass" and self.retries > 0:
            self.outcome = "flaky"


@dataclass
class SuiteRun:
    """A single suite execution snapshot."""

    suite_id: str
    build_id: str
    environment: str
    timestamp_utc: str
    records: list[TestRunRecord] = field(default_factory=list)
    config_digest: str = ""
    dataset_id: str = "synthetic"

    def to_dict(self) -> dict[str, Any]:
        return {
            "suite_id": self.suite_id,
            "build_id": self.build_id,
            "environment": self.environment,
            "timestamp_utc": self.timestamp_utc,
            "config_digest": self.config_digest,
            "dataset_id": self.dataset_id,
            "records": [asdict(r) for r in self.records],
        }


def utc_now() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def load_quarantine(path: Path) -> list[dict[str, Any]]:
    if yaml is None:
        raise SystemExit("PyYAML is required: pip install pyyaml")
    if not path.is_file():
        return []
    data = yaml.safe_load(path.read_text(encoding="utf-8")) or {}
    entries = data.get("entries") or []
    if not isinstance(entries, list):
        raise ValueError("quarantine.entries must be a list")
    return [e for e in entries if isinstance(e, dict)]


def append_suite_run(history_path: Path, suite_run: SuiteRun) -> None:
    history_path.parent.mkdir(parents=True, exist_ok=True)
    with history_path.open("a", encoding="utf-8") as fh:
        fh.write(json.dumps(suite_run.to_dict(), sort_keys=True) + "\n")


def load_history(history_path: Path) -> list[dict[str, Any]]:
    if not history_path.is_file():
        return []
    rows: list[dict[str, Any]] = []
    for line in history_path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line:
            continue
        rows.append(json.loads(line))
    return rows


def compute_required_suite_flake_rate(history: list[dict[str, Any]], suite_id: str | None = None) -> float:
    """Flake rate = flaky outcomes / total scored outcomes in required suites.

    Skipped results are excluded. Critical and non-critical required-suite tests both count.
    """
    total = 0
    flaky = 0
    for run in history:
        if suite_id and run.get("suite_id") != suite_id:
            continue
        for rec in run.get("records") or []:
            if not rec.get("required_suite", True):
                continue
            outcome = rec.get("outcome")
            if outcome in ("skipped",):
                continue
            total += 1
            if outcome == "flaky":
                flaky += 1
    if total == 0:
        return 0.0
    return flaky / total


def evaluate_release_gate(
    *,
    history: list[dict[str, Any]],
    quarantine_entries: list[dict[str, Any]],
    max_flake_rate: float = MAX_FLAKE_RATE,
    suite_id: str | None = None,
) -> dict[str, Any]:
    """Return evaluation payload; release_ok is False on quarantine critical or high flake rate."""
    errors: list[str] = []
    critical_quarantined: list[str] = []
    for entry in quarantine_entries:
        tid = str(entry.get("test_id") or entry.get("id") or "")
        is_critical = bool(entry.get("critical")) or bool(entry.get("release_gate"))
        if is_critical and tid:
            critical_quarantined.append(tid)
            errors.append(f"critical test quarantined: {tid}")

    rate = compute_required_suite_flake_rate(history, suite_id=suite_id)
    if rate >= max_flake_rate:
        errors.append(
            f"required-suite flake rate {rate:.4%} >= limit {max_flake_rate:.4%}"
        )

    return {
        "release_ok": len(errors) == 0,
        "flake_rate": rate,
        "max_flake_rate": max_flake_rate,
        "critical_quarantined": critical_quarantined,
        "errors": errors,
        "evaluated_at_utc": utc_now(),
        "knowledge_base": {
            "nfr": "NFR-033",
            "section": "31.2",
            "rule": "Known flaky rate in required suite < 0.5%; no flaky critical-path / quarantined release-gate tests",
        },
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="cmd", required=True)

    rec = sub.add_parser("record", help="Append a suite run from a JSON file")
    rec.add_argument("--input", type=Path, required=True, help="Suite run JSON")
    rec.add_argument("--history", type=Path, default=DEFAULT_HISTORY)

    ev = sub.add_parser("evaluate", help="Evaluate release gate from history + quarantine")
    ev.add_argument("--history", type=Path, default=DEFAULT_HISTORY)
    ev.add_argument("--quarantine", type=Path, default=DEFAULT_QUARANTINE)
    ev.add_argument("--suite-id", default=None)
    ev.add_argument("--max-flake-rate", type=float, default=MAX_FLAKE_RATE)
    ev.add_argument("--json-out", type=Path, default=None)

    args = parser.parse_args(argv)

    if args.cmd == "record":
        payload = json.loads(args.input.read_text(encoding="utf-8"))
        records = [
            TestRunRecord(
                test_id=r["test_id"],
                suite_id=r.get("suite_id", payload["suite_id"]),
                outcome=r["outcome"],
                critical=bool(r.get("critical", False)),
                required_suite=bool(r.get("required_suite", True)),
                duration_ms=int(r.get("duration_ms", 0)),
                attempt=int(r.get("attempt", 1)),
                retries=int(r.get("retries", 0)),
            )
            for r in payload.get("records") or []
        ]
        suite_run = SuiteRun(
            suite_id=payload["suite_id"],
            build_id=payload.get("build_id", "unknown"),
            environment=payload.get("environment", "ci"),
            timestamp_utc=payload.get("timestamp_utc") or utc_now(),
            records=records,
            config_digest=payload.get("config_digest", ""),
            dataset_id=payload.get("dataset_id", "synthetic"),
        )
        append_suite_run(args.history, suite_run)
        print(f"recorded suite_id={suite_run.suite_id} records={len(records)} -> {args.history}")
        return 0

    if args.cmd == "evaluate":
        history = load_history(args.history)
        quarantine = load_quarantine(args.quarantine)
        result = evaluate_release_gate(
            history=history,
            quarantine_entries=quarantine,
            max_flake_rate=args.max_flake_rate,
            suite_id=args.suite_id,
        )
        text = json.dumps(result, indent=2, sort_keys=True)
        if args.json_out:
            args.json_out.parent.mkdir(parents=True, exist_ok=True)
            args.json_out.write_text(text + "\n", encoding="utf-8")
        print(text)
        return 0 if result["release_ok"] else 2

    return 1


if __name__ == "__main__":
    sys.exit(main())
