"""Unit tests for ACP-1 content_pack_validator (tickets 2362). Do not require network."""

from __future__ import annotations

import hashlib
import json
import sys
from pathlib import Path

import pytest

TOOLS_DIR = Path(__file__).resolve().parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

from content_pack_validator import (  # noqa: E402
    DIMENSION_COUNT,
    ITEM_COUNT,
    canonical_content_bytes,
    validate_pack,
    validate_path,
)


def _sha(pack: dict) -> str:
    return hashlib.sha256(canonical_content_bytes(pack)).hexdigest()


def _loc(wording: str = "stem?", a: str = "yes", b: str = "no") -> dict:
    return {
        "wording": wording,
        "optionA": a,
        "optionB": b,
        "wordingHash": hashlib.sha256(wording.encode("utf-8")).hexdigest(),
    }


def _full_item(index: int, *, pair: str | None = None) -> dict:
    weights = [0.0] * DIMENSION_COUNT
    dim = ((index - 1) % DIMENSION_COUNT) + 1
    weights[dim - 1] = 1.0 if index % 2 else -1.0
    item = {
        "stableKey": f"ACP1-ITM-{index:03d}",
        "ordinal": index,
        "reverseKey": index % 2 == 0,
        "itemQuality": 0.5,
        "weights": weights,
        "localisations": {
            "en": _loc(f"EN question {index}?", "option A", "option B"),
            "ar": _loc(f"سؤال {index}؟", "خيار أ", "خيار ب"),
        },
    }
    if pair:
        item["consistency_pair_id"] = pair
    return item


def _valid_full_pack() -> dict:
    items = [_full_item(i, pair="CP-01" if i in (1, 2) else None) for i in range(1, ITEM_COUNT + 1)]
    pack = {
        "assessment_id": "ACP-1",
        "lifecycle": "candidate_not_production_approved",
        "response_encoding": {"A": 1, "B": -1},
        "items": items,
        "consistencyPairs": [
            {
                "pairId": "CP-01",
                "firstStableKey": "ACP1-ITM-001",
                "secondStableKey": "ACP1-ITM-002",
                "relation": "SAME",
                "weight": 1.0,
            }
        ],
        "authorId": "11111111-1111-1111-1111-111111111111",
        "reviewerId": "22222222-2222-2222-2222-222222222222",
    }
    pack["contentHash"] = _sha(pack)
    return pack


def test_valid_full_pack_passes() -> None:
    result = validate_pack(_valid_full_pack(), verify_hash=True)
    assert result.ok, [i.format() for i in result.issues]


def test_item_count_must_be_100() -> None:
    pack = _valid_full_pack()
    pack["items"] = pack["items"][:99]
    pack["contentHash"] = _sha(pack)
    result = validate_pack(pack, verify_hash=True)
    assert not result.ok
    assert any(i.code == "ITEM_COUNT" for i in result.issues)


def test_weights_must_be_exactly_32() -> None:
    pack = _valid_full_pack()
    pack["items"][0]["weights"] = [0.1] * 31
    pack["contentHash"] = _sha(pack)
    result = validate_pack(pack, verify_hash=True)
    assert not result.ok
    assert any(i.code == "WEIGHTS" for i in result.issues)


def test_both_localisations_required() -> None:
    pack = _valid_full_pack()
    del pack["items"][0]["localisations"]["ar"]
    pack["contentHash"] = _sha(pack)
    result = validate_pack(pack, verify_hash=True)
    assert not result.ok
    assert any(i.code == "LOCALISATION" for i in result.issues)


def test_response_encoding_opposite_polarities() -> None:
    pack = _valid_full_pack()
    pack["response_encoding"] = {"A": 1, "B": 1}
    pack["contentHash"] = _sha(pack)
    result = validate_pack(pack, verify_hash=True)
    assert not result.ok
    assert any(i.code == "RESPONSE_ENCODING" for i in result.issues)


def test_reverse_key_and_coefficient_required() -> None:
    pack = _valid_full_pack()
    del pack["items"][3]["reverseKey"]
    del pack["items"][3]["itemQuality"]
    pack["contentHash"] = _sha(pack)
    result = validate_pack(pack, verify_hash=True)
    codes = {i.code for i in result.issues}
    assert "REVERSE_KEY" in codes
    assert "COEFFICIENT" in codes


def test_consistency_pairs_required() -> None:
    pack = _valid_full_pack()
    pack["consistencyPairs"] = []
    for item in pack["items"]:
        item.pop("consistency_pair_id", None)
    pack["contentHash"] = _sha(pack)
    result = validate_pack(pack, verify_hash=True)
    assert not result.ok
    assert any(i.code == "CONSISTENCY_PAIRS" for i in result.issues)


def test_duplicate_item_ids_rejected() -> None:
    pack = _valid_full_pack()
    pack["items"][5]["stableKey"] = pack["items"][0]["stableKey"]
    pack["contentHash"] = _sha(pack)
    result = validate_pack(pack, verify_hash=True)
    assert any(i.code == "ITEM_ID" for i in result.issues)


def test_hash_mismatch_detected() -> None:
    pack = _valid_full_pack()
    pack["contentHash"] = "0" * 64
    result = validate_pack(pack, verify_hash=True)
    assert any(i.code == "HASH_MISMATCH" for i in result.issues)


def test_lifecycle_required() -> None:
    pack = _valid_full_pack()
    del pack["lifecycle"]
    pack["contentHash"] = _sha(pack)
    result = validate_pack(pack, verify_hash=True)
    assert any(i.code == "LIFECYCLE" for i in result.issues)


def test_production_requires_two_person_distinct_approvers() -> None:
    pack = _valid_full_pack()
    pack["lifecycle"] = "PRODUCTION_APPROVED"
    pack["authorId"] = pack["reviewerId"] = "11111111-1111-1111-1111-111111111111"
    pack["contentHash"] = _sha(pack)
    result = validate_pack(pack, verify_hash=True, require_production_lifecycle=True)
    assert any(i.code == "TWO_PERSON" for i in result.issues)


def test_sparse_candidate_rejected_by_default() -> None:
    sparse = {
        "assessment_id": "ACP-1",
        "lifecycle": "candidate_not_production_approved",
        "language": "en",
        "response_encoding": {"A": 1, "B": -1},
        "sha256": "a" * 64,
        "items": [
            {
                "id": f"ACP1-EN-{i:03d}",
                "order": i,
                "dimension_id": ((i - 1) % 32) + 1,
                "weight_sign": 1,
                "question": f"Q{i}?",
                "option_a": "A",
                "option_b": "B",
                "consistency_pair_id": "CP-01" if i in (1, 2) else "",
            }
            for i in range(1, 101)
        ],
    }
    result = validate_pack(sparse, allow_sparse_candidate=False, verify_hash=False)
    assert not result.ok
    assert any(i.code in {"WEIGHTS", "SPARSE_PACK", "LOCALISATION"} for i in result.issues)


def test_sparse_candidate_allowed_with_flag() -> None:
    sparse = {
        "assessment_id": "ACP-1",
        "lifecycle": "candidate_not_production_approved",
        "language": "en",
        "response_encoding": {"A": 1, "B": -1},
        "sha256": "b" * 64,
        "items": [
            {
                "id": f"ACP1-EN-{i:03d}",
                "order": i,
                "dimension_id": ((i - 1) % 32) + 1,
                "weight_sign": -1 if i % 2 == 0 else 1,
                "question": f"Q{i}?",
                "option_a": "A",
                "option_b": "B",
                "consistency_pair_id": "CP-01" if i in (1, 2) else "",
            }
            for i in range(1, 101)
        ],
    }
    result = validate_pack(sparse, allow_sparse_candidate=True, verify_hash=False)
    assert result.ok, [i.format() for i in result.issues]


def test_validate_path_full_pack_file(tmp_path: Path) -> None:
    pack = _valid_full_pack()
    path = tmp_path / "pack.json"
    path.write_text(json.dumps(pack), encoding="utf-8")
    result = validate_path(path, verify_hash=True)
    assert result.ok, [i.format() for i in result.issues]


def test_cli_main_returns_zero_on_valid(tmp_path: Path, capsys: pytest.CaptureFixture[str]) -> None:
    from content_pack_validator import main

    pack = _valid_full_pack()
    path = tmp_path / "pack.json"
    path.write_text(json.dumps(pack), encoding="utf-8")
    code = main([str(path)])
    assert code == 0
    assert "OK" in capsys.readouterr().out
