#!/usr/bin/env python3
"""Baseline comparisons: affinity matching vs random vs interests-only (KB matching product validity).

Uses pair-level outcome tables. Random baseline may be:
  - precomputed ``random_baseline`` score in [0,1], or
  - simulated by permuting partners within language (reproducible seed).
"""

from __future__ import annotations

import argparse
import math
from pathlib import Path
from typing import Any, Mapping, Sequence

from common import (
    ANALYSIS_SEED,
    affinity_similarity,
    build_synthetic_cohort,
    interests_only_similarity,
    load_jsonl,
    mean,
    pearson,
    safe_div,
    set_seed,
    write_json,
)


def _assoc_completion(scores: Sequence[float], completed: Sequence[bool]) -> float:
    return pearson(list(scores), [1.0 if c else 0.0 for c in completed])


def _assoc_satisfaction(scores: Sequence[float], satisfaction: Sequence[float | None]) -> float:
    xs, ys = [], []
    for s, sat in zip(scores, satisfaction):
        if sat is None:
            continue
        xs.append(s)
        ys.append(float(sat))
    return pearson(xs, ys) if len(xs) >= 3 else float("nan")


def simulate_random_partner_scores(
    pairs: Sequence[Mapping[str, Any]],
    participants_by_id: Mapping[str, Mapping[str, Any]],
    *,
    seed: int = ANALYSIS_SEED,
) -> list[float]:
    """Permute B within language; recompute affinity similarity for sham pairs."""
    rng = set_seed(seed + 99)
    # group indices by language
    by_lang: dict[str, list[int]] = {}
    for i, p in enumerate(pairs):
        by_lang.setdefault(str(p.get("language")), []).append(i)

    out = [0.0] * len(pairs)
    for lang, idxs in by_lang.items():
        b_ids = [pairs[i]["participant_b"] for i in idxs]
        rng.shuffle(b_ids)
        for i, new_b in zip(idxs, b_ids):
            a_id = pairs[i]["participant_a"]
            a = participants_by_id.get(a_id)
            b = participants_by_id.get(new_b)
            if not a or not b or not a.get("vector") or not b.get("vector"):
                out[i] = float(rng.random() * 2 - 1)
            else:
                out[i] = affinity_similarity(
                    a["vector"],
                    b["vector"],
                    a.get("confidence"),
                    b.get("confidence"),
                )
    return out


def analyse_baselines(
    pairs: Sequence[Mapping[str, Any]],
    *,
    participants: Sequence[Mapping[str, Any]] | None = None,
    seed: int = ANALYSIS_SEED,
) -> dict[str, Any]:
    affinity = [float(p.get("affinity_similarity", float("nan"))) for p in pairs]
    interests = [
        float(p["interests_only_similarity"])
        if p.get("interests_only_similarity") is not None
        else float("nan")
        for p in pairs
    ]
    # fill interests if missing and participants available
    if participants and any(math.isnan(x) for x in interests):
        by_id = {p["research_participant_id"]: p for p in participants if p.get("vector")}
        interests = []
        for p in pairs:
            a = by_id.get(p.get("participant_a"))
            b = by_id.get(p.get("participant_b"))
            if a and b:
                interests.append(interests_only_similarity(a["vector"], b["vector"]))
            else:
                interests.append(float("nan"))

    if all(p.get("random_baseline") is not None for p in pairs):
        random_scores = [float(p["random_baseline"]) for p in pairs]
        random_mode = "provided_column"
    elif participants:
        by_id = {p["research_participant_id"]: p for p in participants}
        random_scores = simulate_random_partner_scores(pairs, by_id, seed=seed)
        random_mode = "within_language_permutation"
    else:
        rng = set_seed(seed)
        random_scores = [rng.uniform(-1, 1) for _ in pairs]
        random_mode = "uniform_noise_fallback"

    completed = [bool(p.get("battle_completed")) for p in pairs]
    satisfaction = [p.get("satisfaction_score") for p in pairs]
    safety = [bool(p.get("severe_safety_flag")) for p in pairs]

    def pack(name: str, scores: Sequence[float]) -> dict[str, Any]:
        valid = [(s, c, sat, saf) for s, c, sat, saf in zip(scores, completed, satisfaction, safety) if not math.isnan(s)]
        sc = [t[0] for t in valid]
        return {
            "matcher": name,
            "n": len(sc),
            "mean_score": mean(sc),
            "corr_completion": _assoc_completion(sc, [t[1] for t in valid]) if len(sc) >= 3 else float("nan"),
            "corr_satisfaction": _assoc_satisfaction(sc, [t[2] for t in valid]),
            "corr_severe_safety": pearson(sc, [1.0 if t[3] else 0.0 for t in valid]) if len(sc) >= 3 else float("nan"),
            "completion_rate_top_quartile": _top_quartile_completion(sc, [t[1] for t in valid]),
        }

    def _top_quartile_completion(scores: Sequence[float], comp: Sequence[bool]) -> float:
        if len(scores) < 4:
            return float("nan")
        thr = sorted(scores)[int(0.75 * (len(scores) - 1))]
        sel = [c for s, c in zip(scores, comp) if s >= thr]
        return safe_div(sum(1 for c in sel if c), len(sel) or 1)

    methods = [
        pack("affinity_confidence_aware", affinity),
        pack("interests_only", interests),
        pack("random_baseline", random_scores),
    ]

    # ranking: higher completion association is better for product hypothesis
    ranked = sorted(
        methods,
        key=lambda m: (m["corr_completion"] if not math.isnan(m["corr_completion"]) else -999),
        reverse=True,
    )

    return {
        "analysis": "baseline_matching",
        "kb": "§11 matching / §10.6 product validity baselines",
        "seed": seed,
        "random_mode": random_mode,
        "n_pairs": len(pairs),
        "methods": methods,
        "rank_by_completion_association": [m["matcher"] for m in ranked],
        "affinity_beats_random_on_completion": _beats(
            methods, "affinity_confidence_aware", "random_baseline", "corr_completion"
        ),
        "affinity_beats_interests_on_completion": _beats(
            methods, "affinity_confidence_aware", "interests_only", "corr_completion"
        ),
        "non_diagnostic": True,
    }


def _beats(
    methods: Sequence[Mapping[str, Any]],
    a: str,
    b: str,
    metric: str,
) -> bool | None:
    ma = next(m for m in methods if m["matcher"] == a)
    mb = next(m for m in methods if m["matcher"] == b)
    va, vb = ma[metric], mb[metric]
    if math.isnan(va) or math.isnan(vb):
        return None
    return va > vb


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="ACP-1 baseline matching comparison")
    parser.add_argument("--pairs", type=Path)
    parser.add_argument("--participants", type=Path)
    parser.add_argument("--synthetic", action="store_true")
    parser.add_argument("--out", type=Path, default=Path("out/baseline_matching.json"))
    parser.add_argument("--seed", type=int, default=ANALYSIS_SEED)
    args = parser.parse_args(list(argv) if argv is not None else None)

    if args.synthetic or not args.pairs:
        cohort = build_synthetic_cohort(seed=args.seed)
        pairs = cohort.pairs
        participants = cohort.participants
    else:
        pairs = load_jsonl(args.pairs)
        participants = load_jsonl(args.participants) if args.participants else None

    report = analyse_baselines(pairs, participants=participants, seed=args.seed)
    write_json(args.out, report)
    print(f"wrote {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
