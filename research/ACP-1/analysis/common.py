"""Shared helpers for ACP-1 analysis scripts.

Deterministic, dependency-light (stdlib). Optional JSONL extracts follow
``research/ACP-1/schema/participant-data.schema.json`` and DATA_DICTIONARY.md.
"""

from __future__ import annotations

import json
import math
import random
import statistics
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Iterable, Iterator, Mapping, Sequence

ANALYSIS_SEED = 20260726
DIMENSION_COUNT = 32
LANGUAGE_VALUES = frozenset({"en", "ar"})


def set_seed(seed: int = ANALYSIS_SEED) -> random.Random:
    rng = random.Random(seed)
    return rng


def load_jsonl(path: Path) -> list[dict[str, Any]]:
    rows: list[dict[str, Any]] = []
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line:
            continue
        rows.append(json.loads(line))
    return rows


def load_json(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8"))


def write_json(path: Path, payload: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, indent=2, sort_keys=True) + "\n", encoding="utf-8")


def mean(xs: Sequence[float]) -> float:
    return statistics.fmean(xs) if xs else float("nan")


def safe_div(n: float, d: float) -> float:
    return n / d if d else float("nan")


def pearson(x: Sequence[float], y: Sequence[float]) -> float:
    if len(x) != len(y) or len(x) < 2:
        return float("nan")
    mx, my = mean(x), mean(y)
    num = sum((a - mx) * (b - my) for a, b in zip(x, y))
    denx = math.sqrt(sum((a - mx) ** 2 for a in x))
    deny = math.sqrt(sum((b - my) ** 2 for b in y))
    if denx == 0 or deny == 0:
        return float("nan")
    return num / (denx * deny)


def spearman(x: Sequence[float], y: Sequence[float]) -> float:
    if len(x) != len(y) or len(x) < 2:
        return float("nan")

    def ranks(vals: Sequence[float]) -> list[float]:
        ordered = sorted(enumerate(vals), key=lambda t: t[1])
        r = [0.0] * len(vals)
        i = 0
        while i < len(ordered):
            j = i
            while j + 1 < len(ordered) and ordered[j + 1][1] == ordered[i][1]:
                j += 1
            avg = (i + j) / 2.0 + 1.0
            for k in range(i, j + 1):
                r[ordered[k][0]] = avg
            i = j + 1
        return r

    return pearson(ranks(x), ranks(y))


def cronbach_alpha(item_matrix: Sequence[Sequence[float]]) -> float:
    """item_matrix: n_persons × n_items (numeric scores)."""
    if not item_matrix or not item_matrix[0]:
        return float("nan")
    n_items = len(item_matrix[0])
    if n_items < 2:
        return float("nan")
    # column variances
    cols = list(zip(*item_matrix))
    item_vars = [statistics.pvariance(col) if len(col) > 1 else 0.0 for col in cols]
    totals = [sum(row) for row in item_matrix]
    if len(totals) < 2:
        return float("nan")
    total_var = statistics.pvariance(totals)
    if total_var == 0:
        return float("nan")
    return (n_items / (n_items - 1.0)) * (1.0 - sum(item_vars) / total_var)


def point_biserial(binary: Sequence[int], continuous: Sequence[float]) -> float:
    """Correlation of dichotomous item (0/1) with total score."""
    return pearson([float(b) for b in binary], continuous)


@dataclass
class SyntheticCohort:
    """Minimal in-memory cohort for unit tests and dry runs."""

    participants: list[dict[str, Any]]
    pairs: list[dict[str, Any]]
    meta: dict[str, Any]


def build_synthetic_cohort(
    n_per_language: int = 40,
    n_items: int = 20,
    seed: int = ANALYSIS_SEED,
) -> SyntheticCohort:
    """Generate deterministic EN/AR pilot-like rows (not production data)."""
    rng = set_seed(seed)
    participants: list[dict[str, Any]] = []
    item_ids = [f"ITM-{i:03d}" for i in range(1, n_items + 1)]
    # pairs of consistency: (1,2), (3,4), ...
    consistency_pairs = [
        {"first": item_ids[i], "second": item_ids[i + 1], "relation": "SAME", "weight": 1.0}
        for i in range(0, min(n_items - 1, 6), 2)
    ]

    pid = 0
    for lang in ("en", "ar"):
        for _ in range(n_per_language):
            pid += 1
            # latent trait
            trait = rng.gauss(0.0, 1.0)
            responses = []
            for idx, iid in enumerate(item_ids):
                # higher trait → more +1 answers
                p = 1 / (1 + math.exp(-(trait + (0.1 if lang == "en" else -0.05) * (idx % 3))))
                ans = 1 if rng.random() < p else -1
                # occasional contradiction on pair second item
                responses.append(
                    {
                        "item_id": iid,
                        "ordinal": idx + 1,
                        "answer_value": ans,
                        "answer_label": "A" if ans == 1 else "B",
                        "latency_ms": int(rng.uniform(800, 8000)),
                    }
                )
            # force some one-sided and position patterns
            if pid % 17 == 0:
                for r in responses:
                    r["answer_value"] = 1
                    r["answer_label"] = "A"
            if pid % 19 == 0:
                for r in responses[: max(1, n_items // 3)]:
                    r["answer_value"] = 1
                    r["answer_label"] = "A"

            duration = sum(r["latency_ms"] for r in responses)
            completed = pid % 11 != 0
            vector = [max(-1.0, min(1.0, trait / 3 + rng.gauss(0, 0.05))) for _ in range(DIMENSION_COUNT)]
            # interests-only slice: dimensions 23-30 (1-based) → indices 22-29
            participants.append(
                {
                    "research_participant_id": f"00000000-0000-4000-8000-{pid:012d}",
                    "language": lang,
                    "completion_status": "completed" if completed else "abandoned",
                    "items_answered_count": n_items if completed else n_items // 2,
                    "duration_ms": duration if completed else duration // 2,
                    "responses": responses if completed else responses[: n_items // 2],
                    "vector": vector if completed else None,
                    "confidence": [0.7 + 0.2 * rng.random() for _ in range(DIMENSION_COUNT)]
                    if completed
                    else None,
                    "satisfaction_score": None,
                    "battle_completed": None,
                    "severe_safety_flag": False,
                }
            )

    # predictive pair outcomes among completed same language
    completed = [p for p in participants if p["completion_status"] == "completed" and p["vector"]]
    pairs: list[dict[str, Any]] = []
    for lang in ("en", "ar"):
        cohort = [p for p in completed if p["language"] == lang]
        for i in range(0, len(cohort) - 1, 2):
            a, b = cohort[i], cohort[i + 1]
            sim = affinity_similarity(a["vector"], b["vector"], a["confidence"], b["confidence"])
            # higher sim → higher completion/satisfaction (product hypothesis direction)
            complete = rng.random() < (0.45 + 0.45 * (sim + 1) / 2)
            sat = int(max(1, min(5, round(3 + 2 * sim + rng.gauss(0, 0.4)))))
            safety = rng.random() < 0.05  # rare
            pairs.append(
                {
                    "pair_research_id": f"pair-{lang}-{i}",
                    "language": lang,
                    "participant_a": a["research_participant_id"],
                    "participant_b": b["research_participant_id"],
                    "affinity_similarity": sim,
                    "interests_only_similarity": interests_only_similarity(a["vector"], b["vector"]),
                    "random_baseline": rng.random(),  # placeholder score
                    "battle_completed": complete,
                    "satisfaction_score": sat if complete else None,
                    "severe_safety_flag": safety,
                    "held_out": i % 4 == 0,
                }
            )

    return SyntheticCohort(
        participants=participants,
        pairs=pairs,
        meta={
            "seed": seed,
            "n_items": n_items,
            "item_ids": item_ids,
            "consistency_pairs": consistency_pairs,
            "non_diagnostic": True,
        },
    )


def affinity_similarity(
    va: Sequence[float],
    vb: Sequence[float],
    ca: Sequence[float] | None = None,
    cb: Sequence[float] | None = None,
) -> float:
    """Confidence-aware cosine-like score on [-1,1] (research approximation of KB pair score)."""
    if len(va) != len(vb):
        raise ValueError("vector length mismatch")
    num = 0.0
    den = 0.0
    for i, (a, b) in enumerate(zip(va, vb)):
        w = 1.0
        if ca is not None and cb is not None:
            w = float(ca[i]) * float(cb[i])
        num += w * a * b
        den += w
    return safe_div(num, den)


def interests_only_similarity(va: Sequence[float], vb: Sequence[float]) -> float:
    """Dimensions 23–30 (interest family) only — indices 22..29 inclusive.

    Uses cosine similarity on the interest slice so zero-valued interest dims do
    not dilute agreement on the non-zero interest coordinates.
    """
    idx = range(22, 30)
    a = [float(va[i]) for i in idx]
    b = [float(vb[i]) for i in idx]
    num = sum(x * y for x, y in zip(a, b))
    na = sum(x * x for x in a) ** 0.5
    nb = sum(y * y for y in b) ** 0.5
    return safe_div(num, na * nb)


def filter_language(rows: Iterable[Mapping[str, Any]], language: str) -> list[dict[str, Any]]:
    return [dict(r) for r in rows if r.get("language") == language]


def response_matrix(
    participants: Sequence[Mapping[str, Any]],
    item_ids: Sequence[str],
) -> list[list[float]]:
    """Persons × items with +1/-1; missing as nan."""
    matrix: list[list[float]] = []
    for p in participants:
        by_id = {r["item_id"]: float(r["answer_value"]) for r in p.get("responses") or []}
        matrix.append([by_id.get(iid, float("nan")) for iid in item_ids])
    return matrix


def iter_completed(participants: Sequence[Mapping[str, Any]]) -> Iterator[dict[str, Any]]:
    for p in participants:
        if p.get("completion_status") == "completed":
            yield dict(p)
