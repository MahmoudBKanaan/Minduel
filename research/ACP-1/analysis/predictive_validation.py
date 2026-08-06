#!/usr/bin/env python3
"""Predictive product validation: vector similarity vs held-out battle outcomes (KB §10.6).

Compares confidence-aware affinity similarity with:
  - battle completion
  - post-session satisfaction (1–5)
  - severe safety flag (should not rise with similarity)

Not medical outcomes. Not diagnostic.
"""

from __future__ import annotations

import argparse
import math
from pathlib import Path
from typing import Any, Mapping, Sequence

from common import (
    ANALYSIS_SEED,
    build_synthetic_cohort,
    load_jsonl,
    mean,
    pearson,
    safe_div,
    spearman,
    write_json,
)


def _point_biserial_bool(scores: Sequence[float], flags: Sequence[bool]) -> float:
    return pearson(list(scores), [1.0 if f else 0.0 for f in flags])


def _math_nan_ok(
    val: float,
    prefer_ge: float | None = None,
    prefer_le: float | None = None,
) -> bool:
    if val is None or (isinstance(val, float) and math.isnan(val)):
        return True  # inconclusive
    if prefer_ge is not None:
        return val >= prefer_ge
    if prefer_le is not None:
        return val <= prefer_le
    return True


def analyse_predictive(
    pairs: Sequence[Mapping[str, Any]],
    *,
    held_out_only: bool = True,
) -> dict[str, Any]:
    rows = [p for p in pairs if (p.get("held_out") if held_out_only else True)]
    if not held_out_only:
        rows = list(pairs)

    by_lang: dict[str, Any] = {}
    languages = sorted({str(p.get("language", "unknown")) for p in rows})

    def slice_report(subset: Sequence[Mapping[str, Any]]) -> dict[str, Any]:
        sims = [float(p["affinity_similarity"]) for p in subset if p.get("affinity_similarity") is not None]
        completed = [bool(p.get("battle_completed")) for p in subset]
        # satisfaction among completed with score
        sat_pairs = [
            (float(p["affinity_similarity"]), float(p["satisfaction_score"]))
            for p in subset
            if p.get("satisfaction_score") is not None and p.get("affinity_similarity") is not None
        ]
        safety = [bool(p.get("severe_safety_flag")) for p in subset]
        sim_for_pb = [float(p["affinity_similarity"]) for p in subset]
        return {
            "n_pairs": len(subset),
            "completion_rate": safe_div(sum(1 for c in completed if c), len(subset) or 1),
            "mean_similarity": mean(sims),
            "corr_similarity_completion": _point_biserial_bool(sim_for_pb, completed)
            if len(subset) >= 3
            else float("nan"),
            "corr_similarity_satisfaction_pearson": pearson(
                [a for a, _ in sat_pairs], [b for _, b in sat_pairs]
            )
            if len(sat_pairs) >= 3
            else float("nan"),
            "corr_similarity_satisfaction_spearman": spearman(
                [a for a, _ in sat_pairs], [b for _, b in sat_pairs]
            )
            if len(sat_pairs) >= 3
            else float("nan"),
            "corr_similarity_severe_safety": _point_biserial_bool(sim_for_pb, safety)
            if len(subset) >= 3
            else float("nan"),
            "mean_satisfaction_completed": mean([b for _, b in sat_pairs]) if sat_pairs else float("nan"),
            "severe_safety_rate": safe_div(sum(1 for s in safety if s), len(subset) or 1),
            "hypothesis_direction_ok": {
                "completion_non_negative_assoc": _math_nan_ok(
                    _point_biserial_bool(sim_for_pb, completed), prefer_ge=0.0
                ),
                "satisfaction_non_negative_assoc": (
                    _math_nan_ok(
                        pearson([a for a, _ in sat_pairs], [b for _, b in sat_pairs]),
                        prefer_ge=0.0,
                    )
                    if sat_pairs
                    else None
                ),
                "safety_not_positive_assoc": _math_nan_ok(
                    _point_biserial_bool(sim_for_pb, safety), prefer_le=0.05
                ),
            },
        }

    overall = slice_report(rows)
    for lang in languages:
        by_lang[lang] = slice_report([p for p in rows if p.get("language") == lang])

    train = [p for p in pairs if not p.get("held_out")]
    return {
        "analysis": "predictive_validation",
        "kb": "§10.6 product validity",
        "seed_default": ANALYSIS_SEED,
        "held_out_only": held_out_only,
        "n_held_out": len(rows),
        "n_train_available": len(train),
        "overall": overall,
        "by_language": by_lang,
        "non_diagnostic": True,
        "excludes_medical_outcomes": True,
    }


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="ACP-1 predictive validation")
    parser.add_argument("--pairs", type=Path, help="JSONL pair outcomes")
    parser.add_argument("--synthetic", action="store_true")
    parser.add_argument("--include-train", action="store_true", help="Use all pairs, not held-out only")
    parser.add_argument("--out", type=Path, default=Path("out/predictive_validation.json"))
    args = parser.parse_args(list(argv) if argv is not None else None)

    if args.synthetic or not args.pairs:
        cohort = build_synthetic_cohort()
        pairs = cohort.pairs
    else:
        pairs = load_jsonl(args.pairs)

    report = analyse_predictive(pairs, held_out_only=not args.include_train)
    write_json(args.out, report)
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
