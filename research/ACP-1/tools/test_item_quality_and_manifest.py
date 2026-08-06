"""Tests for item-quality coefficients and signed manifests (tickets 2370–2371)."""

from __future__ import annotations

import json
import sys
from pathlib import Path

import pytest

TOOLS = Path(__file__).resolve().parent
if str(TOOLS) not in sys.path:
    sys.path.insert(0, str(TOOLS))

from item_quality_coefficients import (  # noqa: E402
    CoefficientPolicyError,
    assert_not_manual_production_edit,
    build_coefficient_document,
    coefficients_from_discrimination_report,
)
from signed_manifest import (  # noqa: E402
    ManifestError,
    assert_publication_allowed,
    build_manifest,
    verify_signature,
    weight_matrix_hash,
)


AUTHOR = "11111111-1111-1111-1111-111111111111"
REVIEWER = "22222222-2222-2222-2222-222222222222"
PROD = "33333333-3333-3333-3333-333333333333"
HASH_A = "a" * 64
HASH_B = "b" * 64


def test_build_coefficient_document_forces_manual_edit_false() -> None:
    doc = build_coefficient_document(
        assessment_version="0.1-candidate",
        calibration_version="cal-1",
        content_hash=HASH_A,
        coefficients=[{"item_id": "ACP1-001", "item_quality": 0.75}],
        author_id=AUTHOR,
        reviewer_id=REVIEWER,
        analysis_commit="abc1234",
    )
    assert doc["manual_production_edit"] is False
    assert doc["workflow"]["channel"] == "controlled_calibration_import"
    assert_not_manual_production_edit(doc)


def test_coefficient_rejects_same_author_reviewer() -> None:
    with pytest.raises(CoefficientPolicyError):
        build_coefficient_document(
            assessment_version="0.1",
            calibration_version="cal-1",
            content_hash=HASH_A,
            coefficients=[{"item_id": "x", "item_quality": 0.5}],
            author_id=AUTHOR,
            reviewer_id=AUTHOR,
        )


def test_assert_not_manual_rejects_bad_channel() -> None:
    doc = build_coefficient_document(
        assessment_version="0.1",
        calibration_version="cal-1",
        content_hash=HASH_A,
        coefficients=[{"item_id": "x", "item_quality": 0.5}],
        author_id=AUTHOR,
        reviewer_id=REVIEWER,
    )
    doc["workflow"]["channel"] = "admin_ui"
    with pytest.raises(CoefficientPolicyError):
        assert_not_manual_production_edit(doc)
    doc["workflow"]["channel"] = "controlled_calibration_import"
    doc["manual_production_edit"] = True
    with pytest.raises(CoefficientPolicyError):
        assert_not_manual_production_edit(doc)


def test_coefficients_from_discrimination() -> None:
    report = {
        "discrimination": [
            {"item_id": "i1", "point_biserial_rest": 1.0, "n": 10},
            {"item_id": "i2", "point_biserial_rest": float("nan"), "n": 3},
        ]
    }
    rows = coefficients_from_discrimination_report(report)
    assert rows[0]["item_quality"] == pytest.approx(1.0)
    assert rows[1]["source"] == "default_uncalibrated"


def test_signed_manifest_candidate_not_publishable() -> None:
    man = build_manifest(
        assessment_version="0.1-candidate",
        approval_state="CANDIDATE",
        content_hash=HASH_A,
        weight_hash=HASH_B,
        calibration_version="cal-0",
        analysis_commit="deadbeef",
        author_id=AUTHOR,
        reviewer_id=REVIEWER,
    )
    assert verify_signature(man)
    with pytest.raises(ManifestError, match="PRODUCTION_APPROVED"):
        assert_publication_allowed(man)


def test_signed_manifest_production_publishable() -> None:
    man = build_manifest(
        assessment_version="1.0.0",
        approval_state="PRODUCTION_APPROVED",
        content_hash=HASH_A,
        weight_hash=HASH_B,
        calibration_version="cal-2026.07.1",
        analysis_commit="abc1234def",
        author_id=AUTHOR,
        reviewer_id=REVIEWER,
        production_approver_id=PROD,
    )
    assert man["approval_state"] == "PRODUCTION_APPROVED"
    assert man["content_hash"] == HASH_A
    assert man["weight_hash"] == HASH_B
    assert man["calibration_version"] == "cal-2026.07.1"
    assert man["analysis_commit"] == "abc1234def"
    assert man["approvers"]["author_id"] == AUTHOR
    assert_publication_allowed(man)


def test_weight_matrix_hash_stable() -> None:
    row = [0.0] * 32
    row[0] = 1.0
    h1 = weight_matrix_hash([row, row])
    h2 = weight_matrix_hash([row, row])
    assert h1 == h2
    assert len(h1) == 64


def test_cli_assert_publishable(tmp_path: Path) -> None:
    from signed_manifest import main

    man = build_manifest(
        assessment_version="1.0.0",
        approval_state="PILOT",
        content_hash=HASH_A,
        weight_hash=HASH_B,
        calibration_version="cal-0",
        analysis_commit="abc1234",
        author_id=AUTHOR,
        reviewer_id=REVIEWER,
    )
    path = tmp_path / "m.json"
    path.write_text(json.dumps(man), encoding="utf-8")
    assert main(["assert-publishable", str(path)]) == 1
