#!/usr/bin/env python3
"""Response frequency, completion, item omission, timing (KB §10.6 pilot descriptives)."""

from __future__ import annotations

import argparse
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any, Mapping, Sequence

from common import (
    ANALYSIS_SEED,
    build_synthetic_cohort,
    load_jsonl,
    mean,
    safe_div,
    write_json,
)


def analyse_descriptives(
    participants: Sequence[Mapping[str, Any]],
    *,
    expected_items: int | None = None,
) -> dict[str, Any]:
    by_lang: dict[str, list[Mapping[str, Any]]] = defaultdict(list)
    for p in participants:
        by_lang[str(p.get("language", "unknown"))].append(p)

    overall_status = Counter(str(p.get("completion_status")) for p in participants)
    result: dict[str, Any] = {
        "analysis": "descriptives",
        "kb": "§10.6 pilot",
        "seed_default": ANALYSIS_SEED,
        "n_participants": len(participants),
        "completion_counts": dict(overall_status),
        "completion_rate": safe_div(
            overall_status.get("completed", 0), len(participants) or 1
        ),
        "by_language": {},
    }

    for lang, rows in sorted(by_lang.items()):
        status = Counter(str(p.get("completion_status")) for p in rows)
        completed = [p for p in rows if p.get("completion_status") == "completed"]
        durations = [float(p["duration_ms"]) for p in completed if p.get("duration_ms") is not None]
        # item endorsement
        endorse_a: Counter[str] = Counter()
        endorse_n: Counter[str] = Counter()
        latencies: dict[str, list[float]] = defaultdict(list)
        omit_counts: Counter[str] = Counter()
        # expected item universe from completed responses
        all_items: set[str] = set()
        for p in completed:
            for r in p.get("responses") or []:
                all_items.add(str(r["item_id"]))
        exp = expected_items or (max((len(p.get("responses") or []) for p in completed), default=0))

        for p in rows:
            answered = {str(r["item_id"]) for r in p.get("responses") or []}
            if p.get("completion_status") != "completed" and all_items:
                for iid in all_items:
                    if iid not in answered:
                        omit_counts[iid] += 1
            for r in p.get("responses") or []:
                iid = str(r["item_id"])
                endorse_n[iid] += 1
                if r.get("answer_label") == "A" or r.get("answer_value") == 1:
                    endorse_a[iid] += 1
                if r.get("latency_ms") is not None:
                    latencies[iid].append(float(r["latency_ms"]))

        item_stats = []
        for iid in sorted(endorse_n.keys()):
            item_stats.append(
                {
                    "item_id": iid,
                    "n": endorse_n[iid],
                    "p_label_a": safe_div(endorse_a[iid], endorse_n[iid]),
                    "mean_latency_ms": mean(latencies.get(iid, [])),
                    "omission_count_among_incomplete": omit_counts.get(iid, 0),
                }
            )

        result["by_language"][lang] = {
            "n": len(rows),
            "completion_counts": dict(status),
            "completion_rate": safe_div(status.get("completed", 0), len(rows) or 1),
            "mean_duration_ms_completed": mean(durations),
            "median_duration_ms_completed": (
                sorted(durations)[len(durations) // 2] if durations else float("nan")
            ),
            "expected_items_assumed": exp,
            "item_frequency": item_stats,
        }
    return result


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="ACP-1 descriptive analysis")
    parser.add_argument("--input", type=Path, help="JSONL participant extract")
    parser.add_argument("--synthetic", action="store_true", help="Use synthetic cohort")
    parser.add_argument("--out", type=Path, default=Path("out/descriptives.json"))
    args = parser.parse_args(list(argv) if argv is not None else None)

    if args.synthetic or not args.input:
        cohort = build_synthetic_cohort()
        participants = cohort.participants
    else:
        participants = load_jsonl(args.input)

    report = analyse_descriptives(participants)
    write_json(args.out, report)
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
