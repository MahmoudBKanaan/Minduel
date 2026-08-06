"""Unit tests for golden_vector_generator (ticket 2363). Do not require running full golden suite."""

from __future__ import annotations

import json
import sys
from decimal import Decimal
from pathlib import Path

import pytest

TOOLS = Path(__file__).resolve().parent
if str(TOOLS) not in sys.path:
    sys.path.insert(0, str(TOOLS))

from golden_vector_generator import (  # noqa: E402
    DIMENSION_COUNT,
    ConsistencyPairSpec,
    ItemSpec,
    compute_vector,
    effective_answer,
    evaluate_golden_fixture,
    generate_case,
    to_persisted,
    to_persisted_str,
)


def _sparse_items(n: int = 8) -> list[ItemSpec]:
    items = []
    for i in range(1, n + 1):
        w = [0] * DIMENSION_COUNT
        w[i - 1] = 1 if i % 2 else -1
        items.append(
            ItemSpec(
                id=f"item-{i:03d}",
                weights=w,
                reverse_key=(i == 5),
                quality="0.8" if i % 2 else "1.0",
                ordinal=i,
            )
        )
    return items


def test_effective_answer_reverse_key() -> None:
    assert effective_answer(1, False) == 1
    assert effective_answer(1, True) == -1
    assert effective_answer(-1, True) == 1


def test_zero_denominator_yields_zero_vector_components() -> None:
    items = [ItemSpec(id="a", weights=[0] * 32, reverse_key=False, quality="1")]
    vec = compute_vector(items, {"a": 1})
    assert all(v == Decimal("0.000000") for v in vec)


def test_single_dimension_all_positive() -> None:
    w = [0] * 32
    w[0] = 1
    items = [ItemSpec(id="i1", weights=w, reverse_key=False, quality="1")]
    result = generate_case(items, {"i1": 1}, expected_items=1)
    assert result.vector[0] == "1.000000"
    assert result.vector[1] == "0.000000"
    assert result.confidence[0] != "0.000000"


def test_reverse_key_flips_vector_not_raw_contradiction_pairing() -> None:
    w = [0] * 32
    w[4] = 1
    items = [
        ItemSpec(id="a", weights=w, reverse_key=True, quality="0.8"),
        ItemSpec(id="b", weights=w, reverse_key=False, quality="0.8"),
    ]
    # both raw +1; reverse on a flips vector contribution
    result = generate_case(
        items,
        {"a": 1, "b": 1},
        [ConsistencyPairSpec("a", "b", "SAME", "1")],
        expected_items=2,
    )
    assert result.vector[4] == "0.000000"  # (+1*-1 + 1*1) / 2 = 0
    assert result.weighted_contradiction_rate == "0.000000"  # raw signs same → no contradiction


def test_half_even_scale_six() -> None:
    # 0.1234565 → 0.123456 (6 even); 0.1234575 → 0.123458
    assert to_persisted_str(Decimal("0.1234565")) == "0.123456"
    assert to_persisted_str(Decimal("0.1234575")) == "0.123458"
    assert to_persisted(Decimal("1.5")).as_tuple().exponent == -6


def test_confidence_blend_weights_sum_to_one() -> None:
    from golden_vector_generator import (
        WEIGHT_ANSWERED_RATIO,
        WEIGHT_CONSISTENCY,
        WEIGHT_COVERAGE,
        WEIGHT_ITEM_QUALITY,
    )

    total = WEIGHT_COVERAGE + WEIGHT_CONSISTENCY + WEIGHT_ANSWERED_RATIO + WEIGHT_ITEM_QUALITY
    assert total == Decimal("1.00") or total == Decimal("1.0") or float(total) == pytest.approx(1.0)


def test_generate_case_serialisable() -> None:
    items = _sparse_items(4)
    # only first 4 dims used
    answers = {it.id: 1 for it in items}
    result = generate_case(items, answers, expected_items=4)
    assert len(result.vector) == 32
    assert len(result.confidence) == 32
    payload = result.to_dict()
    json.dumps(payload)


def test_evaluate_fixture_structure_if_present() -> None:
    root = Path(__file__).resolve().parents[3]
    fixture = root / "contracts" / "golden" / "affinity-vector-golden.json"
    if not fixture.is_file():
        pytest.skip("golden fixture not in tree")
    data = json.loads(fixture.read_text(encoding="utf-8"))
    # evaluate first case only for speed in unit test
    mini = {"cases": data["cases"][:1], "precision": data.get("precision")}
    reports = evaluate_golden_fixture(mini)
    assert len(reports) == 1
    assert reports[0]["vector_ok"] is True
    assert reports[0]["confidence_ok"] is True


def test_cli_case_json(tmp_path: Path) -> None:
    from golden_vector_generator import main

    items = _sparse_items(3)
    case = {
        "expectedItems": 3,
        "items": [
            {
                "id": it.id,
                "weights": [str(w) for w in it.weights],
                "reverseKey": it.reverse_key,
                "quality": str(it.quality),
                "ordinal": it.ordinal,
            }
            for it in items
        ],
        "answers": [1, 1, 1],
        "consistencyPairs": [],
    }
    path = tmp_path / "case.json"
    path.write_text(json.dumps(case), encoding="utf-8")
    out = tmp_path / "out.json"
    assert main(["--case-json", str(path), "--out", str(out)]) == 0
    body = json.loads(out.read_text(encoding="utf-8"))
    assert len(body["vector"]) == 32
