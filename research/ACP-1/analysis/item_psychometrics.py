#!/usr/bin/env python3
"""Item discrimination, dimensionality, local dependence, reliability, test-retest (KB §10.6)."""

from __future__ import annotations

import argparse
import math
from collections import defaultdict
from pathlib import Path
from typing import Any, Mapping, Sequence

from common import (
    ANALYSIS_SEED,
    build_synthetic_cohort,
    cronbach_alpha,
    iter_completed,
    load_jsonl,
    mean,
    pearson,
    point_biserial,
    response_matrix,
    write_json,
)


def _item_totals(matrix: Sequence[Sequence[float]], item_index: int) -> tuple[list[int], list[float]]:
    """Binary 0/1 for item vs rest-score (exclude item)."""
    binary: list[int] = []
    rest: list[float] = []
    for row in matrix:
        val = row[item_index]
        if math.isnan(val):
            continue
        binary.append(1 if val > 0 else 0)
        rest.append(sum(v for j, v in enumerate(row) if j != item_index and not math.isnan(v)))
    return binary, rest


def item_discrimination(matrix: Sequence[Sequence[float]], item_ids: Sequence[str]) -> list[dict[str, Any]]:
    out = []
    for j, iid in enumerate(item_ids):
        binary, rest = _item_totals(matrix, j)
        out.append(
            {
                "item_id": iid,
                "n": len(binary),
                "p_high": mean(binary) if binary else float("nan"),
                "point_biserial_rest": point_biserial(binary, rest) if len(binary) >= 3 else float("nan"),
            }
        )
    return out


def local_dependence(
    matrix: Sequence[Sequence[float]],
    item_ids: Sequence[str],
    *,
    threshold: float = 0.4,
) -> dict[str, Any]:
    """Flag item pairs with |residual correlation| heuristic via raw correlation of residuals from mean."""
    n_items = len(item_ids)
    # person mean residual
    residuals: list[list[float]] = []
    for row in matrix:
        vals = [v for v in row if not math.isnan(v)]
        m = mean(vals) if vals else 0.0
        residuals.append([float("nan") if math.isnan(v) else v - m for v in row])

    flagged = []
    for i in range(n_items):
        for j in range(i + 1, n_items):
            xs, ys = [], []
            for row in residuals:
                if not math.isnan(row[i]) and not math.isnan(row[j]):
                    xs.append(row[i])
                    ys.append(row[j])
            r = pearson(xs, ys)
            if not math.isnan(r) and abs(r) >= threshold:
                flagged.append(
                    {
                        "item_a": item_ids[i],
                        "item_b": item_ids[j],
                        "residual_r": r,
                    }
                )
    return {"threshold": threshold, "flagged_pairs": flagged, "n_flagged": len(flagged)}


def dimensionality_proxy(matrix: Sequence[Sequence[float]]) -> dict[str, Any]:
    """Simple PCA-like variance explained by first component via power iteration on covariance."""
    # drop incomplete rows
    complete = [row for row in matrix if all(not math.isnan(v) for v in row)]
    if len(complete) < 3 or not complete[0]:
        return {"status": "insufficient_data", "n": len(complete)}
    n_items = len(complete[0])
    cols = list(zip(*complete))
    means = [mean(c) for c in cols]
    # covariance
    cov = [[0.0] * n_items for _ in range(n_items)]
    n = len(complete)
    for i in range(n_items):
        for j in range(n_items):
            cov[i][j] = sum((complete[p][i] - means[i]) * (complete[p][j] - means[j]) for p in range(n)) / (
                n - 1
            )

    # power iteration
    v = [1.0 / math.sqrt(n_items)] * n_items
    for _ in range(50):
        nv = [sum(cov[i][j] * v[j] for j in range(n_items)) for i in range(n_items)]
        norm = math.sqrt(sum(x * x for x in nv)) or 1.0
        v = [x / norm for x in nv]
    # eigenvalue estimate
    Av = [sum(cov[i][j] * v[j] for j in range(n_items)) for i in range(n_items)]
    lam = sum(v[i] * Av[i] for i in range(n_items))
    total_var = sum(cov[i][i] for i in range(n_items))
    return {
        "status": "ok",
        "n_persons": n,
        "n_items": n_items,
        "first_eigenvalue": lam,
        "total_variance": total_var,
        "variance_ratio_first": (lam / total_var) if total_var else float("nan"),
        "note": "Exploratory proxy only; not a clinical factor model claim.",
    }


def reliability_by_dimension_proxy(
    participants: Sequence[Mapping[str, Any]],
    item_ids: Sequence[str],
    item_primary_dim: Mapping[str, int] | None = None,
) -> dict[str, Any]:
    """Cronbach alpha overall and optional per primary dimension grouping."""
    completed = list(iter_completed(participants))
    matrix = response_matrix(completed, item_ids)
    # replace nan rows skip
    clean = [row for row in matrix if all(not math.isnan(v) for v in row)]
    overall = cronbach_alpha(clean)
    by_dim: dict[str, float] = {}
    if item_primary_dim:
        groups: dict[int, list[int]] = defaultdict(list)
        for idx, iid in enumerate(item_ids):
            if iid in item_primary_dim:
                groups[item_primary_dim[iid]].append(idx)
        for dim, idxs in sorted(groups.items()):
            sub = [[row[j] for j in idxs] for row in clean]
            by_dim[str(dim)] = cronbach_alpha(sub)
    return {
        "cronbach_alpha_all_items": overall,
        "cronbach_alpha_by_primary_dim": by_dim,
        "n_complete_rows": len(clean),
    }


def retest_correlation(
    time1: Sequence[Mapping[str, Any]],
    time2: Sequence[Mapping[str, Any]],
    *,
    id_key: str = "research_participant_id",
) -> dict[str, Any]:
    """Correlate vectors for overlapping research IDs (pilot retest window).

    Named without a ``test_`` prefix so pytest does not collect this analysis helper.
    """
    t2 = {p[id_key]: p for p in time2 if p.get("vector")}
    xs: list[float] = []
    ys: list[float] = []
    n = 0
    dim_cors: list[float] = []
    paired_dims: list[list[float]] = [[] for _ in range(32)]
    paired_dims_y: list[list[float]] = [[] for _ in range(32)]
    for p1 in time1:
        p2 = t2.get(p1.get(id_key))
        if not p2 or not p1.get("vector"):
            continue
        n += 1
        v1, v2 = p1["vector"], p2["vector"]
        xs.append(mean(v1))
        ys.append(mean(v2))
        for d in range(min(32, len(v1), len(v2))):
            paired_dims[d].append(float(v1[d]))
            paired_dims_y[d].append(float(v2[d]))
    for d in range(32):
        dim_cors.append(pearson(paired_dims[d], paired_dims_y[d]))
    return {
        "n_paired": n,
        "mean_vector_pearson": pearson(xs, ys),
        "per_dimension_pearson": dim_cors,
        "median_dimension_pearson": (
            sorted(c for c in dim_cors if not math.isnan(c))[len([c for c in dim_cors if not math.isnan(c)]) // 2]
            if any(not math.isnan(c) for c in dim_cors)
            else float("nan")
        ),
    }


def analyse_item_psychometrics(
    participants: Sequence[Mapping[str, Any]],
    item_ids: Sequence[str],
    *,
    item_primary_dim: Mapping[str, int] | None = None,
    retest_participants: Sequence[Mapping[str, Any]] | None = None,
) -> dict[str, Any]:
    completed = list(iter_completed(participants))
    matrix = response_matrix(completed, item_ids)
    report: dict[str, Any] = {
        "analysis": "item_psychometrics",
        "kb": "§10.6 reliability / item behaviour",
        "seed_default": ANALYSIS_SEED,
        "n_completed": len(completed),
        "discrimination": item_discrimination(matrix, item_ids),
        "local_dependence": local_dependence(matrix, item_ids),
        "dimensionality_proxy": dimensionality_proxy(matrix),
        "reliability": reliability_by_dimension_proxy(participants, item_ids, item_primary_dim),
    }
    if retest_participants is not None:
        report["test_retest"] = retest_correlation(completed, list(retest_participants))
    else:
        report["test_retest"] = {
            "n_paired": 0,
            "note": "No retest wave supplied; pilot protocol may attach time-2 extract.",
        }
    return report


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="ACP-1 item psychometrics")
    parser.add_argument("--input", type=Path)
    parser.add_argument("--synthetic", action="store_true")
    parser.add_argument("--out", type=Path, default=Path("out/item_psychometrics.json"))
    args = parser.parse_args(list(argv) if argv is not None else None)

    if args.synthetic or not args.input:
        cohort = build_synthetic_cohort()
        participants = cohort.participants
        item_ids = cohort.meta["item_ids"]
    else:
        participants = load_jsonl(args.input)
        item_ids = sorted(
            {
                str(r["item_id"])
                for p in participants
                for r in p.get("responses") or []
            }
        )

    report = analyse_item_psychometrics(participants, item_ids)
    write_json(args.out, report)
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
