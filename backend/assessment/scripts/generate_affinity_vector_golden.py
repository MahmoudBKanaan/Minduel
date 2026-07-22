#!/usr/bin/env python3
"""Generate contracts/golden/affinity-vector-golden.json (≥50 fixed response sets)."""

from __future__ import annotations

import json
import random
from decimal import ROUND_HALF_EVEN, Decimal, localcontext
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]  # minduel/
OUT = ROOT / "contracts" / "golden" / "affinity-vector-golden.json"
DIMS = 32
SCALE = Decimal("0.000001")


def D(x) -> Decimal:
    return Decimal(str(x))


def persisted(value: Decimal) -> str:
    with localcontext() as ctx:
        ctx.prec = 16
        ctx.rounding = ROUND_HALF_EVEN
        return format(value.quantize(SCALE, rounding=ROUND_HALF_EVEN), "f")


def calc_vector(items: list[dict], answers: list[int]) -> list[str]:
    """answers: +1 or -1 per item; reverseKey flips sign of answer."""
    out: list[str] = []
    with localcontext() as ctx:
        ctx.prec = 16
        ctx.rounding = ROUND_HALF_EVEN
        for d in range(DIMS):
            num = D(0)
            den = D(0)
            for item, ans in zip(items, answers):
                w = D(item["weights"][d])
                s = D(ans)
                if item.get("reverseKey"):
                    s = -s
                if w == 0:
                    continue
                num += w * s
                den += abs(w)
            if den == 0:
                raw = D(0)
            else:
                raw = num / den
            if raw < -1:
                raw = D(-1)
            elif raw > 1:
                raw = D(1)
            out.append(persisted(raw))
    return out


def calc_confidence(
    items: list[dict],
    answers: list[int],
    pairs: list[dict],
    expected: int,
) -> list[str]:
    answered_ids = {items[i]["id"] for i, a in enumerate(answers) if a is not None}
    answer_by = {items[i]["id"]: answers[i] for i in range(len(items))}
    with localcontext() as ctx:
        ctx.prec = 16
        ctx.rounding = ROUND_HALF_EVEN
        answered_ratio = min(D(len(answered_ids)) / D(expected), D(1))
        # contradiction
        c_w = D(0)
        p_w = D(0)
        for p in pairs:
            a = answer_by.get(p["firstItemId"])
            b = answer_by.get(p["secondItemId"])
            if a is None or b is None:
                continue
            w = D(p["weight"])
            p_w += w
            same = a == b
            contrad = (p["relation"] == "SAME" and not same) or (
                p["relation"] == "OPPOSED" and same
            )
            if contrad:
                c_w += w
        rate = D(0) if p_w == 0 else c_w / p_w
        consistency = D(1) - rate
        if consistency < 0:
            consistency = D(0)

        conf_out: list[str] = []
        for d in range(DIMS):
            cat = D(0)
            ans_abs = D(0)
            q_num = D(0)
            for item in items:
                w = abs(D(item["weights"][d]))
                cat += w
                if item["id"] in answered_ids and w != 0:
                    ans_abs += w
                    q_num += w * D(item["quality"])
            if cat == 0:
                conf_out.append(persisted(D(0)))
                continue
            coverage = ans_abs / cat
            item_q = D(0) if ans_abs == 0 else q_num / ans_abs
            conf = (
                D("0.35") * coverage
                + D("0.30") * consistency
                + D("0.20") * answered_ratio
                + D("0.15") * item_q
            )
            if conf < 0:
                conf = D(0)
            if conf > 1:
                conf = D(1)
            conf_out.append(persisted(conf))
        return conf_out


def item(i: int, primary_dim: int, weight: str, reverse: bool = False, quality: str = "1.0") -> dict:
    weights = ["0"] * DIMS
    weights[primary_dim] = weight
    return {
        "id": f"item-{i:03d}",
        "ordinal": i,
        "reverseKey": reverse,
        "quality": quality,
        "weights": weights,
    }


def case(
    case_id: str,
    category: str,
    description: str,
    items: list[dict],
    answers: list[int],
    pairs: list[dict] | None = None,
    expected_items: int | None = None,
) -> dict:
    pairs = pairs or []
    expected = expected_items if expected_items is not None else len(items)
    return {
        "id": case_id,
        "category": category,
        "description": description,
        "expectedItems": expected,
        "items": items,
        "answers": answers,  # +1 / -1 aligned with items order
        "consistencyPairs": pairs,
        "expectedVector": calc_vector(items, answers),
        "expectedConfidence": calc_confidence(items, answers, pairs, expected),
    }


def sparse_items(n: int = 8) -> list[dict]:
    items = []
    for i in range(1, n + 1):
        dim = (i - 1) % DIMS
        sign = "1" if i % 2 == 1 else "-1"
        items.append(item(i, dim, sign, reverse=(i % 5 == 0), quality="0.8" if i % 3 else "1.0"))
    return items


def main() -> None:
    cases: list[dict] = []
    base = sparse_items(8)

    # 1 all-A (+1)
    cases.append(
        case(
            "all-a-8",
            "all-A",
            "All answers +1 (option A encoding) on 8 sparse items",
            base,
            [1] * 8,
        )
    )
    # 2 all-B (-1)
    cases.append(
        case(
            "all-b-8",
            "all-B",
            "All answers -1 (option B encoding) on 8 sparse items",
            base,
            [-1] * 8,
        )
    )
    # 3 alternating
    cases.append(
        case(
            "alternating-8",
            "alternating",
            "Alternating +1/-1 answers",
            base,
            [1 if i % 2 == 0 else -1 for i in range(8)],
        )
    )
    # 4 reverse keys explicit
    rev_items = [
        item(1, 0, "1", reverse=True),
        item(2, 0, "1", reverse=False),
        item(3, 1, "-1", reverse=True),
        item(4, 1, "1", reverse=False),
    ]
    cases.append(
        case(
            "reverse-keys-basic",
            "reverse-keys",
            "Reverse-key items flip contribution sign of s_i",
            rev_items,
            [1, 1, 1, 1],
        )
    )
    # 5 contradiction SAME pair
    pair_items = [item(1, 0, "1"), item(2, 0, "1"), item(3, 2, "1")]
    cases.append(
        case(
            "contradiction-same",
            "contradictions",
            "SAME consistency pair with opposite answers",
            pair_items,
            [1, -1, 1],
            pairs=[
                {
                    "firstItemId": "item-001",
                    "secondItemId": "item-002",
                    "relation": "SAME",
                    "weight": "1.0",
                }
            ],
        )
    )
    # 6 OPPOSED satisfied
    cases.append(
        case(
            "opposed-consistent",
            "contradictions",
            "OPPOSED pair with opposite answers (no contradiction)",
            pair_items,
            [1, -1, 1],
            pairs=[
                {
                    "firstItemId": "item-001",
                    "secondItemId": "item-002",
                    "relation": "OPPOSED",
                    "weight": "1.0",
                }
            ],
        )
    )
    # 7 missing denominator — all zero weights for most dims
    zero_items = [
        item(1, 0, "0"),
        item(2, 0, "0"),
    ]
    # force pure zeros
    for it in zero_items:
        it["weights"] = ["0"] * DIMS
    cases.append(
        case(
            "missing-denominator-all-zero",
            "missing-denominator",
            "All weights zero → vector and confidence zeros",
            zero_items,
            [1, -1],
        )
    )
    # 8 single dim only
    single = [item(1, 5, "0.5"), item(2, 5, "0.5")]
    cases.append(
        case(
            "single-dimension-coverage",
            "missing-denominator",
            "Only dimension 6 has mass; others zero denominator",
            single,
            [1, 1],
        )
    )

    # reverse-key sweep (several)
    for k in range(4):
        items = [item(i, (i + k) % DIMS, "1", reverse=(i % 2 == 0)) for i in range(1, 7)]
        cases.append(
            case(
                f"reverse-keys-sweep-{k}",
                "reverse-keys",
                f"Reverse-key sweep pattern k={k}",
                items,
                [1 if (i + k) % 3 else -1 for i in range(6)],
            )
        )

    # alternating variants
    for n in (4, 6, 10, 12):
        items = sparse_items(n)
        cases.append(
            case(
                f"alternating-n{n}",
                "alternating",
                f"Alternating answers n={n}",
                items,
                [1 if i % 2 == 0 else -1 for i in range(n)],
            )
        )

    # all-A / all-B for more sizes
    for n in (4, 10, 16):
        items = sparse_items(n)
        cases.append(case(f"all-a-n{n}", "all-A", f"All +1 n={n}", items, [1] * n))
        cases.append(case(f"all-b-n{n}", "all-B", f"All -1 n={n}", items, [-1] * n))

    # contradiction variants
    for rel, ans, tag in [
        ("SAME", [1, 1], "same-agree"),
        ("SAME", [1, -1], "same-conflict"),
        ("OPPOSED", [1, 1], "opposed-conflict"),
        ("OPPOSED", [1, -1], "opposed-agree"),
    ]:
        items = [item(1, 0, "1"), item(2, 0, "1")]
        cases.append(
            case(
                f"pair-{tag}",
                "contradictions",
                f"Pair relation={rel} answers={ans}",
                items,
                ans,
                pairs=[
                    {
                        "firstItemId": "item-001",
                        "secondItemId": "item-002",
                        "relation": rel,
                        "weight": "0.75",
                    }
                ],
            )
        )

    # missing denominator partial: dim without weights
    for d_only in (0, 7, 15, 31):
        items = [item(1, d_only, "1"), item(2, d_only, "-0.5")]
        cases.append(
            case(
                f"denom-only-dim-{d_only+1}",
                "missing-denominator",
                f"Mass only on dimension {d_only+1}",
                items,
                [1, -1],
            )
        )

    # random seeded deterministic (weights chosen for exact DECIMAL64 / HALF_EVEN parity)
    rng = random.Random(20260729)
    for seed_i in range(20):
        n = 8
        items = []
        for i in range(1, n + 1):
            dim = rng.randrange(0, DIMS)
            w = rng.choice(["1", "0.5", "-0.5", "-1"])
            items.append(
                item(i, dim, w, reverse=rng.random() < 0.25, quality=rng.choice(["0.5", "1.0"]))
            )
        answers = [rng.choice([1, -1]) for _ in range(n)]
        pairs = []
        if seed_i % 3 == 0:
            pairs = [
                {
                    "firstItemId": "item-001",
                    "secondItemId": "item-002",
                    "relation": rng.choice(["SAME", "OPPOSED"]),
                    "weight": "1.0",
                }
            ]
        cases.append(
            case(
                f"random-seed-{seed_i:02d}",
                "random-seeded",
                f"Deterministic RNG case seed branch {seed_i}",
                items,
                answers,
                pairs=pairs,
                expected_items=n,
            )
        )

    # ensure ≥50
    assert len(cases) >= 50, len(cases)

    pack = {
        "schemaVersion": "1.0",
        "title": "Minduel Affinity Vector golden fixtures",
        "knowledgeBase": "§10.4 / §10.5",
        "precision": {
            "intermediateMathContext": "DECIMAL64",
            "persistedScale": 6,
            "persistedRounding": "HALF_EVEN",
            "documentation": "docs/architecture/vector-precision.md",
        },
        "encoding": {"A": 1, "B": -1},
        "dimensionCount": 32,
        "caseCount": len(cases),
        "cases": cases,
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(pack, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {OUT} cases={len(cases)}")


if __name__ == "__main__":
    main()
