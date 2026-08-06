#!/usr/bin/env python3
"""Proxy / fairness analysis on legally approved minimised audit data (KB §10.6).

Uses only permitted strata (language, optional age_band / region_band) and product
outcomes. Documents unavailable protected-attribute limitations in the report payload
and FAIRNESS_LIMITATIONS.md.

Non-diagnostic. Not a legal certification of non-discrimination.
"""

from __future__ import annotations

import argparse
from collections import defaultdict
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

# Attributes that must never appear as analysis dimensions in this pipeline.
PROHIBITED_STRATA_KEYS = frozenset(
    {
        "gender",
        "sex",
        "ethnicity",
        "race",
        "religion",
        "disability",
        "health_status",
        "diagnosis",
        "latitude",
        "longitude",
        "gps",
        "exact_location",
        "sexual_orientation",
        "email",
        "phone",
        "legal_name",
        "government_id",
    }
)

ALLOWED_STRATA_KEYS = frozenset({"language", "age_band", "region_band"})

UNAVAILABLE_PROTECTED_ATTRIBUTES = [
    {
        "attribute": "gender_or_sex",
        "status": "unavailable",
        "reason": "Not collected for matching or required research extracts (D-007).",
    },
    {
        "attribute": "ethnicity_or_race",
        "status": "unavailable",
        "reason": "Not collected; prohibited in participant-data schema.",
    },
    {
        "attribute": "religion",
        "status": "unavailable",
        "reason": "Not collected; prohibited in participant-data schema.",
    },
    {
        "attribute": "disability_or_health",
        "status": "unavailable",
        "reason": "Not collected; health data minimised (D-027).",
    },
    {
        "attribute": "exact_location",
        "status": "unavailable",
        "reason": "Exact location not collected (D-027); only optional coarse region_band.",
    },
]


def assert_no_prohibited_fields(rows: Sequence[Mapping[str, Any]]) -> list[str]:
    """Return list of prohibited keys found (empty if clean)."""
    found: set[str] = set()
    for row in rows:
        for key in row.keys():
            if key.lower() in PROHIBITED_STRATA_KEYS:
                found.add(key)
    return sorted(found)


def _cell_metrics(rows: Sequence[Mapping[str, Any]]) -> dict[str, Any]:
    n = len(rows)
    completed = [p for p in rows if p.get("completion_status") == "completed"]
    confs = []
    for p in completed:
        c = p.get("confidence")
        if isinstance(c, list) and c:
            confs.append(mean([float(x) for x in c]))
    eligible = sum(1 for p in completed if p.get("matching_eligible") is True)
    safety = sum(1 for p in rows if p.get("severe_safety_flag") is True)
    abandoned = sum(1 for p in rows if p.get("completion_status") == "abandoned")
    return {
        "n": n,
        "n_completed": len(completed),
        "completion_rate": safe_div(len(completed), n or 1),
        "abandonment_rate": safe_div(abandoned, n or 1),
        "mean_mean_confidence": mean(confs) if confs else float("nan"),
        "matching_eligible_rate_among_completed": safe_div(eligible, len(completed) or 1),
        "severe_safety_rate": safe_div(safety, n or 1),
    }


def strata_report(
    participants: Sequence[Mapping[str, Any]],
    key: str,
    *,
    min_cell: int = 20,
) -> dict[str, Any]:
    if key not in ALLOWED_STRATA_KEYS:
        raise ValueError(f"strata key {key!r} is not in allowed set {sorted(ALLOWED_STRATA_KEYS)}")
    buckets: dict[str, list[Mapping[str, Any]]] = defaultdict(list)
    for p in participants:
        raw = p.get(key)
        label = str(raw) if raw is not None else "missing"
        buckets[label].append(p)

    cells = []
    suppressed = []
    for label, rows in sorted(buckets.items()):
        metrics = _cell_metrics(rows)
        if metrics["n"] < min_cell:
            suppressed.append({"stratum": label, "n": metrics["n"], "reason": "below_min_cell"})
            cells.append(
                {
                    "stratum": label,
                    "n": metrics["n"],
                    "suppressed": True,
                    "metrics": None,
                }
            )
        else:
            cells.append({"stratum": label, "n": metrics["n"], "suppressed": False, "metrics": metrics})

    # crude disparity: max-min completion among unsuppressed
    rates = [
        c["metrics"]["completion_rate"]
        for c in cells
        if not c["suppressed"] and c["metrics"] is not None
    ]
    disparity = (max(rates) - min(rates)) if len(rates) >= 2 else 0.0
    return {
        "strata_key": key,
        "min_cell": min_cell,
        "cells": cells,
        "suppressed_cells": suppressed,
        "completion_rate_range": disparity,
        "flag_material_completion_gap": disparity >= 0.15,
    }


def analyse_fairness_proxy(
    participants: Sequence[Mapping[str, Any]],
    pairs: Sequence[Mapping[str, Any]] | None = None,
    *,
    min_cell: int = 20,
) -> dict[str, Any]:
    prohibited = assert_no_prohibited_fields(list(participants) + list(pairs or []))
    if prohibited:
        # Hard fail path for contaminated extracts
        return {
            "analysis": "fairness_proxy",
            "status": "rejected_prohibited_fields",
            "prohibited_fields_found": prohibited,
            "message": "Extract contains prohibited protected/direct-identifier fields; refuse analysis.",
            "unavailable_protected_attributes": UNAVAILABLE_PROTECTED_ATTRIBUTES,
            "limitations_doc": "research/ACP-1/FAIRNESS_LIMITATIONS.md",
        }

    language = strata_report(participants, "language", min_cell=min_cell)
    # optional bands only if present
    has_age = any(p.get("age_band") is not None for p in participants)
    has_region = any(p.get("region_band") is not None for p in participants)
    optional = {}
    if has_age:
        optional["age_band"] = strata_report(participants, "age_band", min_cell=min_cell)
    if has_region:
        optional["region_band"] = strata_report(participants, "region_band", min_cell=min_cell)

    pair_by_lang: dict[str, Any] = {}
    if pairs:
        by_l: dict[str, list] = defaultdict(list)
        for pair in pairs:
            by_l[str(pair.get("language", "unknown"))].append(pair)
        for lang, rows in sorted(by_l.items()):
            if len(rows) < min_cell:
                pair_by_lang[lang] = {"n": len(rows), "suppressed": True}
            else:
                pair_by_lang[lang] = {
                    "n": len(rows),
                    "suppressed": False,
                    "completion_rate": safe_div(
                        sum(1 for p in rows if p.get("battle_completed")), len(rows)
                    ),
                    "severe_safety_rate": safe_div(
                        sum(1 for p in rows if p.get("severe_safety_flag")), len(rows)
                    ),
                    "mean_satisfaction": mean(
                        [
                            float(p["satisfaction_score"])
                            for p in rows
                            if p.get("satisfaction_score") is not None
                        ]
                    ),
                }

    return {
        "analysis": "fairness_proxy",
        "status": "ok",
        "kb": "§10.6 fairness/proxy review",
        "seed_default": ANALYSIS_SEED,
        "allowed_strata": sorted(ALLOWED_STRATA_KEYS),
        "prohibited_fields_found": [],
        "unavailable_protected_attributes": UNAVAILABLE_PROTECTED_ATTRIBUTES,
        "limitations_summary": (
            "Gender, ethnicity, religion, disability, exact location and direct identifiers "
            "are unavailable; analyses use language and optional coarse age/region bands only."
        ),
        "limitations_doc": "research/ACP-1/FAIRNESS_LIMITATIONS.md",
        "language_strata": language,
        "optional_strata": optional,
        "pair_outcomes_by_language": pair_by_lang,
        "overall": _cell_metrics(list(participants)),
        "non_diagnostic": True,
        "not_legal_certification": True,
    }


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="ACP-1 fairness/proxy analysis")
    parser.add_argument("--input", type=Path)
    parser.add_argument("--pairs", type=Path)
    parser.add_argument("--synthetic", action="store_true")
    parser.add_argument("--min-cell", type=int, default=20)
    parser.add_argument("--out", type=Path, default=Path("out/fairness_proxy.json"))
    args = parser.parse_args(list(argv) if argv is not None else None)

    if args.synthetic or not args.input:
        cohort = build_synthetic_cohort()
        # attach optional coarse bands for demo strata without protected attributes
        participants = []
        for i, p in enumerate(cohort.participants):
            q = dict(p)
            q["age_band"] = ["18-24", "25-34", "35-44", "prefer_not"][i % 4]
            q["region_band"] = ["SA", "AE", "GB", "prefer_not"][i % 4]
            q["matching_eligible"] = p.get("completion_status") == "completed"
            participants.append(q)
        pairs = cohort.pairs
    else:
        participants = load_jsonl(args.input)
        pairs = load_jsonl(args.pairs) if args.pairs else []

    report = analyse_fairness_proxy(participants, pairs, min_cell=args.min_cell)
    write_json(args.out, report)
    print(f"wrote {args.out} status={report.get('status')}")
    return 0 if report.get("status") != "rejected_prohibited_fields" else 2


if __name__ == "__main__":
    raise SystemExit(main())
