#!/usr/bin/env python3
"""English/Arabic differential item functioning and measurement-equivalence proxies (KB §10.6).

Methods are **product research** approximations (Mantel-Haenszel-style odds ratios on
score strata; mean vector profile distance). Not a clinical measurement claim.
"""

from __future__ import annotations

import argparse
import math
from collections import defaultdict
from pathlib import Path
from typing import Any, Mapping, Sequence

from common import (
    ANALYSIS_SEED,
    build_synthetic_cohort,
    iter_completed,
    load_jsonl,
    mean,
    response_matrix,
    safe_div,
    write_json,
)


def _total_score(row: Sequence[float]) -> float:
    vals = [v for v in row if not math.isnan(v)]
    return sum(vals)


def mantel_haenszel_dif(
    en_matrix: Sequence[Sequence[float]],
    ar_matrix: Sequence[Sequence[float]],
    item_ids: Sequence[str],
    *,
    n_strata: int = 4,
) -> list[dict[str, Any]]:
    """
    For each item, stratify by total score (pooled), compute MH odds ratio for P(high response).
    high = answer > 0.
    """
    results = []
    if not en_matrix or not ar_matrix:
        return results

    def stratify(matrix: Sequence[Sequence[float]]) -> list[tuple[Sequence[float], float]]:
        scored = [(row, _total_score(row)) for row in matrix if any(not math.isnan(v) for v in row)]
        return scored

    en_s = stratify(en_matrix)
    ar_s = stratify(ar_matrix)
    all_scores = [s for _, s in en_s] + [s for _, s in ar_s]
    if len(all_scores) < n_strata:
        return [{"error": "insufficient_rows_for_strata"}]

    qs = []
    for i in range(1, n_strata):
        rank = int(len(all_scores) * i / n_strata)
        qs.append(sorted(all_scores)[min(rank, len(all_scores) - 1)])

    def bucket(score: float) -> int:
        b = 0
        for q in qs:
            if score > q:
                b += 1
        return b

    for j, iid in enumerate(item_ids):
        # MH: sum a_k d_k / n_k  over  sum b_k c_k / n_k
        num = 0.0
        den = 0.0
        strata_used = 0
        for s in range(n_strata):
            # a = en high, b = en low, c = ar high, d = ar low
            a = b = c = d = 0
            for row, sc in en_s:
                if bucket(sc) != s or math.isnan(row[j]):
                    continue
                if row[j] > 0:
                    a += 1
                else:
                    b += 1
            for row, sc in ar_s:
                if bucket(sc) != s or math.isnan(row[j]):
                    continue
                if row[j] > 0:
                    c += 1
                else:
                    d += 1
            n_k = a + b + c + d
            if n_k == 0:
                continue
            strata_used += 1
            num += (a * d) / n_k
            den += (b * c) / n_k
        if den == 0:
            mh = float("inf") if num > 0 else float("nan")
        else:
            mh = num / den
        # flag moderate DIF if OR far from 1
        log_mh = math.log(mh) if mh not in (0, float("inf")) and not math.isnan(mh) and mh > 0 else float("nan")
        flag = (not math.isnan(log_mh)) and abs(log_mh) >= math.log(2)  # OR >= 2 or <= 0.5
        results.append(
            {
                "item_id": iid,
                "mantel_haenszel_or": mh if mh != float("inf") else None,
                "log_mh": log_mh,
                "strata_used": strata_used,
                "flag_moderate_dif": flag,
            }
        )
    return results


def measurement_equivalence_proxy(
    en_vectors: Sequence[Sequence[float]],
    ar_vectors: Sequence[Sequence[float]],
) -> dict[str, Any]:
    """Compare mean profiles and within-language vector correlations (exploratory)."""
    if not en_vectors or not ar_vectors:
        return {"status": "insufficient_data"}
    dim = len(en_vectors[0])
    en_means = [mean([v[d] for v in en_vectors]) for d in range(dim)]
    ar_means = [mean([v[d] for v in ar_vectors]) for d in range(dim)]
    profile_l2 = math.sqrt(sum((en_means[d] - ar_means[d]) ** 2 for d in range(dim)))
    # mean absolute dimension shift
    mad = mean([abs(en_means[d] - ar_means[d]) for d in range(dim)])
    return {
        "status": "ok",
        "n_en": len(en_vectors),
        "n_ar": len(ar_vectors),
        "mean_profile_en": en_means,
        "mean_profile_ar": ar_means,
        "profile_l2_distance": profile_l2,
        "mean_abs_dimension_shift": mad,
        "flag_profile_shift": mad >= 0.25,
        "note": "Equivalence proxy only; full SEM/IRT multi-group models may replace this stage.",
    }


def analyse_dif(
    participants: Sequence[Mapping[str, Any]],
    item_ids: Sequence[str],
) -> dict[str, Any]:
    en = [p for p in iter_completed(participants) if p.get("language") == "en"]
    ar = [p for p in iter_completed(participants) if p.get("language") == "ar"]
    en_m = response_matrix(en, item_ids)
    ar_m = response_matrix(ar, item_ids)
    en_v = [p["vector"] for p in en if p.get("vector")]
    ar_v = [p["vector"] for p in ar if p.get("vector")]
    dif_items = mantel_haenszel_dif(en_m, ar_m, item_ids)
    flagged = [d for d in dif_items if d.get("flag_moderate_dif")]
    return {
        "analysis": "dif_measurement_equivalence",
        "kb": "§10.6 language differences / DIF",
        "seed_default": ANALYSIS_SEED,
        "n_en_completed": len(en),
        "n_ar_completed": len(ar),
        "dif_items": dif_items,
        "n_flagged_dif_items": len(flagged),
        "flagged_item_ids": [d["item_id"] for d in flagged if "item_id" in d],
        "measurement_equivalence_proxy": measurement_equivalence_proxy(en_v, ar_v),
        "non_diagnostic": True,
    }


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="ACP-1 EN/AR DIF analysis")
    parser.add_argument("--input", type=Path)
    parser.add_argument("--synthetic", action="store_true")
    parser.add_argument("--out", type=Path, default=Path("out/dif_equivalence.json"))
    args = parser.parse_args(list(argv) if argv is not None else None)

    if args.synthetic or not args.input:
        cohort = build_synthetic_cohort()
        participants = cohort.participants
        item_ids = cohort.meta["item_ids"]
    else:
        participants = load_jsonl(args.input)
        item_ids = sorted(
            {str(r["item_id"]) for p in participants for r in p.get("responses") or []}
        )

    report = analyse_dif(participants, item_ids)
    write_json(args.out, report)
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
