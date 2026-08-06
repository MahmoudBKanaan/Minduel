#!/usr/bin/env python3
"""Response-position bias, acquiescence / one-sided patterns, contradiction rates (KB §10.5 flags)."""

from __future__ import annotations

import argparse
from collections import defaultdict
from pathlib import Path
from typing import Any, Mapping, Sequence

from common import (
    ANALYSIS_SEED,
    build_synthetic_cohort,
    iter_completed,
    load_jsonl,
    mean,
    safe_div,
    write_json,
)


def position_bias(participants: Sequence[Mapping[str, Any]]) -> dict[str, Any]:
    """P(A) by ordinal position; early vs late thirds."""
    by_ord: dict[int, list[int]] = defaultdict(list)
    for p in participants:
        for r in p.get("responses") or []:
            ord_ = int(r.get("ordinal") or 0)
            if ord_ <= 0:
                continue
            high = 1 if (r.get("answer_label") == "A" or r.get("answer_value") == 1) else 0
            by_ord[ord_].append(high)
    series = [
        {"ordinal": o, "n": len(v), "p_a": mean(v)}
        for o, v in sorted(by_ord.items())
    ]
    if not series:
        return {"status": "empty", "by_ordinal": []}
    npos = len(series)
    third = max(1, npos // 3)
    early = [s["p_a"] for s in series[:third]]
    late = [s["p_a"] for s in series[-third:]]
    return {
        "by_ordinal": series,
        "mean_p_a_early_third": mean(early),
        "mean_p_a_late_third": mean(late),
        "early_minus_late": mean(early) - mean(late),
        "flag_position_bias": abs(mean(early) - mean(late)) >= 0.10,
    }


def acquiescence_and_one_sided(
    participants: Sequence[Mapping[str, Any]],
    *,
    one_sided_threshold: float = 0.90,
) -> dict[str, Any]:
    """Acquiescence ≈ high rate of label A; one-sided = |mean(s)| high."""
    rows = []
    flags = 0
    for p in iter_completed(participants):
        res = p.get("responses") or []
        if not res:
            continue
        a_rate = mean([1 if (r.get("answer_label") == "A" or r.get("answer_value") == 1) else 0 for r in res])
        signs = [float(r.get("answer_value", 0)) for r in res]
        mean_sign = mean(signs)
        one_sided = abs(mean_sign) >= (2 * one_sided_threshold - 1)  # e.g. 0.9 → |mean|>=0.8
        # also extreme same-label rate
        if a_rate >= one_sided_threshold or a_rate <= (1 - one_sided_threshold):
            one_sided = True
        if one_sided:
            flags += 1
        rows.append(
            {
                "research_participant_id": p.get("research_participant_id"),
                "p_label_a": a_rate,
                "mean_answer_value": mean_sign,
                "one_sided_flag": one_sided,
            }
        )
    return {
        "threshold": one_sided_threshold,
        "n_completed": len(rows),
        "n_one_sided_flagged": flags,
        "rate_one_sided": safe_div(flags, len(rows) or 1),
        "mean_p_label_a": mean([r["p_label_a"] for r in rows]),
        "participants": rows,
    }


def contradiction_rates(
    participants: Sequence[Mapping[str, Any]],
    pairs: Sequence[Mapping[str, Any]],
) -> dict[str, Any]:
    """
    pairs: {first, second, relation SAME|OPPOSED, weight}
    Uses raw answer_value signs (pre-reverse); content packs may reverse-key separately.
    """
    pair_stats = []
    person_rates = []
    for p in iter_completed(participants):
        by_id = {str(r["item_id"]): int(r["answer_value"]) for r in p.get("responses") or []}
        w_con = 0.0
        w_tot = 0.0
        for pair in pairs:
            a = by_id.get(str(pair["first"]))
            b = by_id.get(str(pair["second"]))
            if a is None or b is None:
                continue
            w = float(pair.get("weight", 1.0))
            w_tot += w
            same = a == b
            rel = str(pair.get("relation", "SAME")).upper()
            contradicted = (rel == "SAME" and not same) or (rel == "OPPOSED" and same)
            if contradicted:
                w_con += w
        rate = safe_div(w_con, w_tot) if w_tot else 0.0
        person_rates.append(rate)

    for pair in pairs:
        n = 0
        n_con = 0
        for p in iter_completed(participants):
            by_id = {str(r["item_id"]): int(r["answer_value"]) for r in p.get("responses") or []}
            a = by_id.get(str(pair["first"]))
            b = by_id.get(str(pair["second"]))
            if a is None or b is None:
                continue
            n += 1
            same = a == b
            rel = str(pair.get("relation", "SAME")).upper()
            if (rel == "SAME" and not same) or (rel == "OPPOSED" and same):
                n_con += 1
        pair_stats.append(
            {
                "first": pair["first"],
                "second": pair["second"],
                "relation": pair.get("relation", "SAME"),
                "n": n,
                "contradiction_rate": safe_div(n_con, n),
            }
        )

    return {
        "mean_person_contradiction_rate": mean(person_rates) if person_rates else 0.0,
        "median_person_contradiction_rate": (
            sorted(person_rates)[len(person_rates) // 2] if person_rates else 0.0
        ),
        "pair_stats": pair_stats,
        "consistency_proxy_mean": 1.0 - (mean(person_rates) if person_rates else 0.0),
    }


def analyse_response_styles(
    participants: Sequence[Mapping[str, Any]],
    pairs: Sequence[Mapping[str, Any]] | None = None,
) -> dict[str, Any]:
    pairs = list(pairs or [])
    by_lang: dict[str, Any] = {}
    languages = sorted({str(p.get("language")) for p in participants})
    for lang in languages:
        subset = [p for p in participants if p.get("language") == lang]
        by_lang[lang] = {
            "position_bias": position_bias(subset),
            "acquiescence_one_sided": acquiescence_and_one_sided(subset),
            "contradictions": contradiction_rates(subset, pairs),
        }
    return {
        "analysis": "response_styles",
        "kb": "§10.5 quality flags / pilot",
        "seed_default": ANALYSIS_SEED,
        "by_language": by_lang,
        "overall": {
            "position_bias": position_bias(list(participants)),
            "acquiescence_one_sided": {
                k: v
                for k, v in acquiescence_and_one_sided(participants).items()
                if k != "participants"
            },
            "contradictions": contradiction_rates(participants, pairs),
        },
    }


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="ACP-1 response style analysis")
    parser.add_argument("--input", type=Path)
    parser.add_argument("--synthetic", action="store_true")
    parser.add_argument("--out", type=Path, default=Path("out/response_styles.json"))
    args = parser.parse_args(list(argv) if argv is not None else None)

    if args.synthetic or not args.input:
        cohort = build_synthetic_cohort()
        participants = cohort.participants
        pairs = cohort.meta["consistency_pairs"]
    else:
        participants = load_jsonl(args.input)
        pairs = []

    report = analyse_response_styles(participants, pairs)
    # strip bulky participant lists from language sections for default output
    for lang in report["by_language"].values():
        acq = lang.get("acquiescence_one_sided") or {}
        acq.pop("participants", None)
    write_json(args.out, report)
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
