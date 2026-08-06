#!/usr/bin/env python3
"""Authoritative ACP-1 / Affinity Vector golden generator (KB §10.4 / §10.5).

Mirrors backend ``AffinityVectorCalculator`` / ``AffinityConfidenceCalculator``:

* Intermediate arithmetic: decimal **DECIMAL64** (precision 16, HALF_EVEN)
* Persisted scale: **6** decimals, **HALF_EVEN** (banker's rounding)
* Zero denominator ⇒ vector_k = 0, confidence_k = 0
* reverseKey flips the effective answer sign before weighting
* confidence blend: 0.35·coverage + 0.30·consistency + 0.20·answered_ratio + 0.15·item_quality

Non-diagnostic. Not for clinical or high-impact decisions.
"""

from __future__ import annotations

import argparse
import json
import sys
from dataclasses import asdict, dataclass, field
from decimal import ROUND_HALF_EVEN, Context, Decimal, localcontext
from pathlib import Path
from typing import Any, Iterable, Mapping, Sequence

DIMENSION_COUNT = 32
DEFAULT_EXPECTED_ITEMS = 100
PERSISTED_SCALE = 6

# Java MathContext.DECIMAL64: precision 16, HALF_EVEN
DECIMAL64 = Context(prec=16, rounding=ROUND_HALF_EVEN)

WEIGHT_COVERAGE = Decimal("0.35")
WEIGHT_CONSISTENCY = Decimal("0.30")
WEIGHT_ANSWERED_RATIO = Decimal("0.20")
WEIGHT_ITEM_QUALITY = Decimal("0.15")

D = Decimal


@dataclass(frozen=True)
class ConsistencyPairSpec:
    first_item_id: str
    second_item_id: str
    relation: str  # SAME | OPPOSED
    weight: str = "1"


@dataclass(frozen=True)
class ItemSpec:
    id: str
    weights: Sequence[str | float | int | Decimal]  # length 32
    reverse_key: bool = False
    quality: str | float | Decimal = "0"
    ordinal: int | None = None


@dataclass
class GoldenCaseResult:
    vector: list[str]
    confidence: list[str]
    coverage: list[str]
    item_quality: list[str]
    answered_ratio: str
    consistency: str
    weighted_contradiction_rate: str
    expected_items: int
    answered_items: int
    precision: dict[str, Any] = field(
        default_factory=lambda: {
            "intermediate": "DECIMAL64",
            "persistedScale": PERSISTED_SCALE,
            "persistedRounding": "HALF_EVEN",
        }
    )

    def to_dict(self) -> dict[str, Any]:
        return asdict(self)


def to_decimal(value: Any) -> Decimal:
    if isinstance(value, Decimal):
        return value
    if isinstance(value, bool):
        raise TypeError("bool is not a numeric weight/answer")
    return D(str(value))


def to_persisted(value: Decimal) -> Decimal:
    """Scale 6, HALF_EVEN — matches VectorPrecision.toPersisted."""
    quant = D("1").scaleb(-PERSISTED_SCALE)  # 0.000001
    with localcontext(DECIMAL64):
        # Apply HALF_EVEN quantize in a high-precision context first
        qctx = Context(prec=28, rounding=ROUND_HALF_EVEN)
        return value.quantize(quant, context=qctx)


def to_persisted_str(value: Decimal) -> str:
    return f"{to_persisted(value):.{PERSISTED_SCALE}f}"


def clamp(value: Decimal, lo: Decimal, hi: Decimal) -> Decimal:
    if value < lo:
        return lo
    if value > hi:
        return hi
    return value


def effective_answer(answer: int, reverse_key: bool) -> int:
    """Map stored binary answer s ∈ {-1,+1} through reverseKey."""
    if answer not in (-1, 1):
        raise ValueError(f"answer must be -1 or +1, got {answer}")
    return -answer if reverse_key else answer


def _weights_row(item: ItemSpec) -> list[Decimal]:
    if len(item.weights) != DIMENSION_COUNT:
        raise ValueError(f"item {item.id}: expected {DIMENSION_COUNT} weights, got {len(item.weights)}")
    return [to_decimal(w) for w in item.weights]


def compute_vector(
    items: Sequence[ItemSpec],
    answers: Mapping[str, int],
) -> list[Decimal]:
    """KB §10.4 dense vector (persisted Decimals)."""
    answered_items = [it for it in items if it.id in answers]
    out: list[Decimal] = []
    with localcontext(DECIMAL64) as ctx:
        for k in range(DIMENSION_COUNT):
            numerator = D(0)
            denominator = D(0)
            for it in answered_items:
                w = _weights_row(it)[k]
                if w == 0:
                    continue
                s = D(effective_answer(answers[it.id], it.reverse_key))
                numerator = ctx.add(numerator, ctx.multiply(w, s))
                denominator = ctx.add(denominator, abs(w))
            if denominator == 0:
                out.append(to_persisted(D(0)))
            else:
                raw = ctx.divide(numerator, denominator)
                out.append(to_persisted(clamp(raw, D(-1), D(1))))
    return out


def _weighted_contradiction_rate(
    pairs: Sequence[ConsistencyPairSpec],
    answers: Mapping[str, int],
) -> Decimal:
    """Contradiction on raw stored signs (matches Java confidence input; reverseKey not applied)."""
    with localcontext(DECIMAL64) as ctx:
        contradiction_w = D(0)
        total_w = D(0)
        for pair in pairs:
            if pair.first_item_id not in answers or pair.second_item_id not in answers:
                continue
            a = int(answers[pair.first_item_id])
            b = int(answers[pair.second_item_id])
            w = to_decimal(pair.weight)
            total_w = ctx.add(total_w, w)
            same_sign = a == b
            rel = pair.relation.upper()
            contradicted = (rel == "SAME" and not same_sign) or (rel == "OPPOSED" and same_sign)
            if contradicted:
                contradiction_w = ctx.add(contradiction_w, w)
        if total_w == 0:
            return D(0)
        return ctx.divide(contradiction_w, total_w)


def compute_confidence(
    items: Sequence[ItemSpec],
    answers: Mapping[str, int],
    pairs: Sequence[ConsistencyPairSpec] | None = None,
    *,
    expected_items: int = DEFAULT_EXPECTED_ITEMS,
) -> tuple[list[Decimal], dict[str, Any]]:
    """KB §10.5 confidence; returns (confidence[32], breakdown)."""
    pairs = pairs or []
    answered_ids = set(answers.keys())

    with localcontext(DECIMAL64) as ctx:
        answered_ratio = min(D(len(answered_ids)) / D(expected_items), D(1))
        wcr = _weighted_contradiction_rate(pairs, answers)
        consistency = clamp(D(1) - wcr, D(0), D(1))

        coverage_list: list[Decimal] = []
        quality_list: list[Decimal] = []
        conf_list: list[Decimal] = []

        for k in range(DIMENSION_COUNT):
            catalogue_abs = D(0)
            answered_abs = D(0)
            quality_num = D(0)
            for it in items:
                w = abs(_weights_row(it)[k])
                catalogue_abs = ctx.add(catalogue_abs, w)
                if it.id in answered_ids and w != 0:
                    answered_abs = ctx.add(answered_abs, w)
                    q = to_decimal(it.quality)
                    quality_num = ctx.add(quality_num, ctx.multiply(w, q))

            if catalogue_abs == 0:
                coverage_list.append(to_persisted(D(0)))
                quality_list.append(to_persisted(D(0)))
                conf_list.append(to_persisted(D(0)))
                continue

            coverage = ctx.divide(answered_abs, catalogue_abs)
            item_quality = D(0) if answered_abs == 0 else ctx.divide(quality_num, answered_abs)
            conf = (
                ctx.multiply(WEIGHT_COVERAGE, coverage)
                + ctx.multiply(WEIGHT_CONSISTENCY, consistency)
                + ctx.multiply(WEIGHT_ANSWERED_RATIO, answered_ratio)
                + ctx.multiply(WEIGHT_ITEM_QUALITY, item_quality)
            )
            coverage_list.append(to_persisted(coverage))
            quality_list.append(to_persisted(item_quality))
            conf_list.append(to_persisted(clamp(conf, D(0), D(1))))

    breakdown = {
        "answered_ratio": to_persisted(answered_ratio),
        "consistency": to_persisted(consistency),
        "weighted_contradiction_rate": to_persisted(wcr),
        "coverage": coverage_list,
        "item_quality": quality_list,
    }
    return conf_list, breakdown


def generate_case(
    items: Sequence[ItemSpec],
    answers: Mapping[str, int],
    pairs: Sequence[ConsistencyPairSpec] | None = None,
    *,
    expected_items: int | None = None,
) -> GoldenCaseResult:
    """Compute golden vector + confidence for one response set."""
    exp = expected_items if expected_items is not None else max(len(items), 1)
    vector = compute_vector(items, answers)
    conf, br = compute_confidence(items, answers, pairs, expected_items=exp)
    return GoldenCaseResult(
        vector=[to_persisted_str(v) for v in vector],
        confidence=[to_persisted_str(c) for c in conf],
        coverage=[to_persisted_str(c) for c in br["coverage"]],
        item_quality=[to_persisted_str(q) for q in br["item_quality"]],
        answered_ratio=to_persisted_str(br["answered_ratio"]),
        consistency=to_persisted_str(br["consistency"]),
        weighted_contradiction_rate=to_persisted_str(br["weighted_contradiction_rate"]),
        expected_items=exp,
        answered_items=len(answers),
    )


def item_spec_from_golden_dict(raw: Mapping[str, Any]) -> ItemSpec:
    return ItemSpec(
        id=str(raw["id"]),
        weights=list(raw["weights"]),
        reverse_key=bool(raw.get("reverseKey", raw.get("reverse_key", False))),
        quality=raw.get("quality", raw.get("itemQuality", "0")),
        ordinal=raw.get("ordinal"),
    )


def pairs_from_golden(raw_pairs: Sequence[Mapping[str, Any]] | None) -> list[ConsistencyPairSpec]:
    out: list[ConsistencyPairSpec] = []
    for p in raw_pairs or []:
        out.append(
            ConsistencyPairSpec(
                first_item_id=str(p.get("firstItemId") or p.get("firstStableKey") or p["first_item_id"]),
                second_item_id=str(p.get("secondItemId") or p.get("secondStableKey") or p["second_item_id"]),
                relation=str(p.get("relation", "SAME")),
                weight=str(p.get("weight", "1")),
            )
        )
    return out


def answers_from_golden_case(case: Mapping[str, Any], items: Sequence[ItemSpec]) -> dict[str, int]:
    """Map parallel answers[] array or answers-by-id onto item ids."""
    raw = case.get("answers")
    if isinstance(raw, Mapping):
        return {str(k): int(v) for k, v in raw.items()}
    if isinstance(raw, list):
        if len(raw) != len(items):
            raise ValueError(
                f"case {case.get('id')}: answers length {len(raw)} != items length {len(items)}"
            )
        return {it.id: int(a) for it, a in zip(items, raw)}
    raise ValueError("answers must be list or mapping")


def evaluate_golden_fixture(fixture: Mapping[str, Any]) -> list[dict[str, Any]]:
    """Recompute all cases; return list of {id, ok, diffs...}."""
    reports: list[dict[str, Any]] = []
    for case in fixture.get("cases", []):
        items = [item_spec_from_golden_dict(it) for it in case["items"]]
        answers = answers_from_golden_case(case, items)
        pairs = pairs_from_golden(case.get("consistencyPairs"))
        expected_items = int(case.get("expectedItems", len(items)))
        result = generate_case(items, answers, pairs, expected_items=expected_items)
        exp_v = [str(x) for x in case.get("expectedVector", [])]
        exp_c = [str(x) for x in case.get("expectedConfidence", [])]
        vec_ok = exp_v == result.vector if exp_v else True
        conf_ok = exp_c == result.confidence if exp_c else True
        reports.append(
            {
                "id": case.get("id"),
                "ok": vec_ok and conf_ok,
                "vector_ok": vec_ok,
                "confidence_ok": conf_ok,
                "computed_vector": result.vector,
                "computed_confidence": result.confidence,
                "expected_vector": exp_v,
                "expected_confidence": exp_c,
            }
        )
    return reports


def load_json(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8"))


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Golden Affinity Vector generator (KB §10.4/§10.5)")
    parser.add_argument(
        "--fixture",
        type=Path,
        help="Path to affinity-vector-golden.json to recompute and verify",
    )
    parser.add_argument(
        "--case-json",
        type=Path,
        help="Single case JSON (items, answers, optional consistencyPairs)",
    )
    parser.add_argument(
        "--out",
        type=Path,
        help="Write computed result JSON",
    )
    parser.add_argument(
        "--strict",
        action="store_true",
        help="Exit non-zero if fixture cases diverge from expected*",
    )
    args = parser.parse_args(list(argv) if argv is not None else None)

    if args.fixture:
        fixture = load_json(args.fixture)
        reports = evaluate_golden_fixture(fixture)
        failed = [r for r in reports if not r["ok"]]
        summary = {
            "fixture": str(args.fixture),
            "caseCount": len(reports),
            "passed": len(reports) - len(failed),
            "failed": len(failed),
            "cases": reports,
        }
        text = json.dumps(summary, indent=2)
        if args.out:
            args.out.write_text(text + "\n", encoding="utf-8")
        else:
            print(text)
        if args.strict and failed:
            print(f"FAIL: {len(failed)} golden case(s) mismatched", file=sys.stderr)
            return 1
        print(f"OK: {summary['passed']}/{summary['caseCount']} cases matched expected" if not failed else
              f"WARN: {len(failed)} mismatch(es) (use --strict to fail)", file=sys.stderr)
        return 0

    if args.case_json:
        case = load_json(args.case_json)
        items = [item_spec_from_golden_dict(it) for it in case["items"]]
        answers = answers_from_golden_case(case, items)
        pairs = pairs_from_golden(case.get("consistencyPairs"))
        result = generate_case(
            items,
            answers,
            pairs,
            expected_items=int(case.get("expectedItems", len(items))),
        )
        payload = result.to_dict()
        text = json.dumps(payload, indent=2)
        if args.out:
            args.out.write_text(text + "\n", encoding="utf-8")
        else:
            print(text)
        return 0

    parser.error("provide --fixture or --case-json")
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
