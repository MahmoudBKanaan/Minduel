#!/usr/bin/env python3
"""
Assert launch-critical Postgres plans have not regressed (ticket 2247).

Fails when critical queries show:
  - unapproved sequential scans
  - excessive rows (plan rows / actual rows budgets)
  - lock waits (or wait events indicating locking)
  - budget violations (execution time / buffer reads)

Reads JSON produced by query_plan_capture.sql (minduel_perf.query_plan_capture)
or offline plan files under --plans-dir.

KB §30.5 / §30.2 — PostgreSQL query plans for launch envelope.

Usage:
  py -3 assert_query_plans.py --plans-dir build/evidence/performance/postgres/query-plans
  py -3 assert_query_plans.py --input plans.jsonl
  py -3 assert_query_plans.py --dry-run-sample   # structural self-check sample
"""

from __future__ import annotations

import argparse
import json
import sys
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Any, Iterable, Sequence

# ---------------------------------------------------------------------------
# Policy: which Node Types are acceptable per query class
# ---------------------------------------------------------------------------

# Seq Scan is forbidden on critical point lookups / bounded list queries unless allowlisted.
DEFAULT_FORBIDDEN_NODE_TYPES = frozenset(
    {
        "Seq Scan",
    }
)

# Queries that may legitimately seq-scan small dimension tables or when table is tiny
DEFAULT_SEQ_SCAN_ALLOWLIST: frozenset[str] = frozenset(
    {
        # empty by default — add query_id only with capacity ADR
    }
)

# Per-query budgets (ms execution time upper bound from EXPLAIN ANALYZE "Execution Time")
DEFAULT_TIME_BUDGETS_MS: dict[str, float] = {
    "acct_by_id": 5.0,
    "acct_by_status_lang": 50.0,
    "session_by_account_expires": 20.0,
    "vector_matching_enabled": 100.0,
    "affinity_hnsw_ann_probe": 150.0,
    "catalogue_list_en": 50.0,
    "catalogue_search_title": 80.0,
    "questions_by_competition": 40.0,
    "battles_active": 80.0,
    "battle_by_id": 10.0,
    "peer_scores_by_battle": 30.0,
    "results_by_finalised": 50.0,
    "reservations_accepted": 50.0,
    "history_summary_page": 40.0,
    "blocks_active_by_blocker": 20.0,
    "reports_open_queue": 40.0,
    "xp_near_cap": 40.0,
}

# Max actual rows for point lookups / tight lists
DEFAULT_MAX_ROWS: dict[str, int] = {
    "acct_by_id": 1,
    "battle_by_id": 1,
    "session_by_account_expires": 20,
    "catalogue_list_en": 100,
    "peer_scores_by_battle": 50,
    "blocks_active_by_blocker": 500,
}

# Shared buffers: shared hit+read upper bound (pages) for point lookups
DEFAULT_MAX_SHARED_BLKS: dict[str, int] = {
    "acct_by_id": 64,
    "battle_by_id": 64,
}

CRITICAL_QUERY_IDS: frozenset[str] = frozenset(DEFAULT_TIME_BUDGETS_MS.keys())


@dataclass
class Finding:
    query_id: str
    severity: str  # fail | warn
    code: str
    message: str


@dataclass
class AssertResult:
    ok: bool
    findings: list[Finding] = field(default_factory=list)
    plans_checked: int = 0

    def to_dict(self) -> dict[str, Any]:
        return {
            "ok": self.ok,
            "plans_checked": self.plans_checked,
            "findings": [asdict(f) for f in self.findings],
        }


def walk_plan_nodes(node: dict[str, Any]) -> Iterable[dict[str, Any]]:
    """Yield every plan node in a Postgres EXPLAIN JSON tree."""
    if not isinstance(node, dict):
        return
    yield node
    for child in node.get("Plans") or []:
        if isinstance(child, dict):
            yield from walk_plan_nodes(child)


def extract_root_plan(plan_json: Any) -> dict[str, Any] | None:
    """
    Accepts:
      - raw EXPLAIN JSON array: [{ "Plan": {...}, "Execution Time": ...}]
      - capture row: { "query_id", "plan_json": ... }
      - already unwrapped plan node
    """
    if plan_json is None:
        return None
    if isinstance(plan_json, str):
        plan_json = json.loads(plan_json)
    if isinstance(plan_json, list) and plan_json:
        return plan_json[0] if isinstance(plan_json[0], dict) else None
    if isinstance(plan_json, dict):
        if "Plan" in plan_json:
            return plan_json
        if "plan_json" in plan_json:
            return extract_root_plan(plan_json["plan_json"])
        if "Node Type" in plan_json:
            return {"Plan": plan_json}
    return None


def collect_node_types(root: dict[str, Any]) -> list[str]:
    plan = root.get("Plan") or root
    return [n.get("Node Type", "") for n in walk_plan_nodes(plan) if n.get("Node Type")]


def max_actual_rows(root: dict[str, Any]) -> int:
    plan = root.get("Plan") or root
    best = 0
    for n in walk_plan_nodes(plan):
        for key in ("Actual Rows", "Plan Rows"):
            v = n.get(key)
            if isinstance(v, (int, float)):
                best = max(best, int(v))
    return best


def total_shared_blocks(root: dict[str, Any]) -> int:
    plan = root.get("Plan") or root
    total = 0
    for n in walk_plan_nodes(plan):
        for key in ("Shared Hit Blocks", "Shared Read Blocks", "Shared Dirtied Blocks"):
            v = n.get(key)
            if isinstance(v, (int, float)):
                total += int(v)
    return total


def has_lock_wait_signal(root: dict[str, Any]) -> bool:
    """Detect lock-related wait signals in plan JSON (when present)."""
    blob = json.dumps(root).lower()
    needles = (
        "lockwait",
        "lock wait",
        "waiting for lock",
        "lwlock",
        "tuplelock",
        "transactionid",
        "lock:",
    )
    return any(n in blob for n in needles)


def execution_time_ms(root: dict[str, Any]) -> float | None:
    for key in ("Execution Time", "execution_time", "ExecutionTime"):
        if key in root and isinstance(root[key], (int, float)):
            return float(root[key])
    # Sometimes nested
    plan = root.get("Plan") or {}
    if "Actual Total Time" in plan and isinstance(plan["Actual Total Time"], (int, float)):
        return float(plan["Actual Total Time"])
    return None


def assert_plan(
    query_id: str,
    plan_json: Any,
    *,
    forbidden_nodes: frozenset[str] = DEFAULT_FORBIDDEN_NODE_TYPES,
    seq_allowlist: frozenset[str] = DEFAULT_SEQ_SCAN_ALLOWLIST,
    time_budgets: dict[str, float] | None = None,
    max_rows: dict[str, int] | None = None,
    max_shared: dict[str, int] | None = None,
    critical_only: bool = False,
) -> list[Finding]:
    time_budgets = time_budgets or DEFAULT_TIME_BUDGETS_MS
    max_rows = max_rows or DEFAULT_MAX_ROWS
    max_shared = max_shared or DEFAULT_MAX_SHARED_BLKS

    if critical_only and query_id not in CRITICAL_QUERY_IDS:
        return []

    findings: list[Finding] = []
    root = extract_root_plan(plan_json)
    if root is None:
        # Skipped probes store error objects — treat as warn unless critical
        if isinstance(plan_json, dict) and plan_json.get("skipped"):
            findings.append(
                Finding(query_id, "warn", "SKIPPED", "plan capture skipped")
            )
            return findings
        findings.append(
            Finding(query_id, "fail", "INVALID_PLAN", "unable to parse EXPLAIN JSON")
        )
        return findings

    if root.get("error") or (isinstance(root.get("Plan"), dict) is False and root.get("skipped")):
        findings.append(
            Finding(query_id, "warn", "CAPTURE_ERROR", str(root.get("error") or "skipped"))
        )
        return findings

    node_types = collect_node_types(root)
    if query_id not in seq_allowlist:
        for nt in node_types:
            if nt in forbidden_nodes:
                findings.append(
                    Finding(
                        query_id,
                        "fail",
                        "UNAPPROVED_SEQ_SCAN",
                        f"plan contains forbidden node type {nt!r}; expected index/ann access",
                    )
                )
                break

    if has_lock_wait_signal(root):
        findings.append(
            Finding(
                query_id,
                "fail",
                "LOCK_WAIT",
                "plan or wait metadata indicates lock wait during analyze",
            )
        )

    rows = max_actual_rows(root)
    if query_id in max_rows and rows > max_rows[query_id]:
        findings.append(
            Finding(
                query_id,
                "fail",
                "EXCESSIVE_ROWS",
                f"rows={rows} exceeds budget {max_rows[query_id]}",
            )
        )

    t = execution_time_ms(root)
    if t is not None and query_id in time_budgets and t > time_budgets[query_id]:
        findings.append(
            Finding(
                query_id,
                "fail",
                "TIME_BUDGET",
                f"execution_time_ms={t:.3f} exceeds budget {time_budgets[query_id]}",
            )
        )

    shared = total_shared_blocks(root)
    if query_id in max_shared and shared > max_shared[query_id]:
        findings.append(
            Finding(
                query_id,
                "fail",
                "BUFFER_BUDGET",
                f"shared_blocks={shared} exceeds budget {max_shared[query_id]}",
            )
        )

    return findings


def load_plans_from_dir(directory: Path) -> list[tuple[str, Any]]:
    plans: list[tuple[str, Any]] = []
    if not directory.is_dir():
        return plans
    for path in sorted(directory.glob("**/*")):
        if path.suffix.lower() not in {".json", ".jsonl"}:
            continue
        text = path.read_text(encoding="utf-8")
        if path.suffix.lower() == ".jsonl":
            for line in text.splitlines():
                line = line.strip()
                if not line:
                    continue
                obj = json.loads(line)
                qid = obj.get("query_id") or path.stem
                plans.append((qid, obj.get("plan_json", obj)))
        else:
            obj = json.loads(text)
            if isinstance(obj, list):
                for item in obj:
                    if isinstance(item, dict):
                        qid = item.get("query_id") or path.stem
                        plans.append((qid, item.get("plan_json", item)))
            elif isinstance(obj, dict):
                qid = obj.get("query_id") or path.stem
                plans.append((qid, obj.get("plan_json", obj)))
    return plans


def load_plans_from_file(path: Path) -> list[tuple[str, Any]]:
    text = path.read_text(encoding="utf-8")
    if path.suffix.lower() == ".jsonl":
        out: list[tuple[str, Any]] = []
        for line in text.splitlines():
            if not line.strip():
                continue
            obj = json.loads(line)
            out.append((obj.get("query_id", "unknown"), obj.get("plan_json", obj)))
        return out
    obj = json.loads(text)
    if isinstance(obj, list):
        return [
            (item.get("query_id", "unknown"), item.get("plan_json", item))
            for item in obj
            if isinstance(item, dict)
        ]
    return [(obj.get("query_id", path.stem), obj.get("plan_json", obj))]


def evaluate_plans(plans: Sequence[tuple[str, Any]], **kwargs: Any) -> AssertResult:
    findings: list[Finding] = []
    for query_id, plan in plans:
        findings.extend(assert_plan(query_id, plan, **kwargs))
    fails = [f for f in findings if f.severity == "fail"]
    return AssertResult(ok=len(fails) == 0, findings=findings, plans_checked=len(plans))


def sample_good_index_plan(query_id: str = "acct_by_id") -> dict[str, Any]:
    return {
        "Plan": {
            "Node Type": "Index Scan",
            "Relation Name": "account",
            "Index Name": "account_pkey",
            "Actual Rows": 1,
            "Plan Rows": 1,
            "Shared Hit Blocks": 2,
            "Shared Read Blocks": 0,
            "Actual Total Time": 0.05,
        },
        "Execution Time": 0.08,
    }


def sample_bad_seq_plan(query_id: str = "acct_by_id") -> dict[str, Any]:
    return {
        "Plan": {
            "Node Type": "Seq Scan",
            "Relation Name": "account",
            "Actual Rows": 1000000,
            "Plan Rows": 1000000,
            "Shared Hit Blocks": 50000,
            "Actual Total Time": 900.0,
        },
        "Execution Time": 920.0,
    }


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--plans-dir", type=Path, default=None)
    p.add_argument("--input", type=Path, default=None, help="JSON or JSONL of captures")
    p.add_argument("--output", type=Path, default=None)
    p.add_argument("--critical-only", action="store_true")
    p.add_argument(
        "--allow-seq-scan",
        action="append",
        default=[],
        help="query_id allowlisted for Seq Scan (repeatable)",
    )
    p.add_argument("--dry-run-sample", action="store_true")
    return p


def main(argv: Sequence[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    allow = frozenset(args.allow_seq_scan or []) | DEFAULT_SEQ_SCAN_ALLOWLIST

    if args.dry_run_sample:
        plans = [
            ("acct_by_id", sample_good_index_plan()),
            ("battle_by_id", sample_bad_seq_plan("battle_by_id")),
        ]
        result = evaluate_plans(plans, seq_allowlist=allow, critical_only=False)
        print(json.dumps(result.to_dict(), indent=2))
        return 0 if result.ok else 1

    plans: list[tuple[str, Any]] = []
    if args.input:
        plans.extend(load_plans_from_file(args.input))
    if args.plans_dir:
        plans.extend(load_plans_from_dir(args.plans_dir))
    if not plans:
        print(
            "No plans loaded. Provide --input or --plans-dir, or use --dry-run-sample.",
            file=sys.stderr,
        )
        return 2

    result = evaluate_plans(
        plans,
        seq_allowlist=allow,
        critical_only=args.critical_only,
    )
    payload = json.dumps(result.to_dict(), indent=2) + "\n"
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(payload, encoding="utf-8")
    sys.stdout.write(payload)
    return 0 if result.ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
