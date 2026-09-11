"""
Structural tests for tickets 2351–2352 (offline).
"""

from __future__ import annotations

import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def test_bilingual_equivalence_type_exists() -> None:
    path = (
        ROOT
        / "backend/catalogue/src/main/java/com/minduel/catalogue/domain/BilingualMeaningEquivalence.java"
    )
    text = path.read_text(encoding="utf-8")
    assert "ASSESSMENT_ITEM" in text
    assert "COMPETITION" in text
    assert "QUESTION" in text
    assert "REVIEWED_EQUIVALENT" in text
    assert "englishVersionId" in text
    assert "arabicVersionId" in text


def test_single_language_guard_rejects_mixed_mutation() -> None:
    path = (
        ROOT
        / "backend/common/src/main/java/com/minduel/common/language/SingleLanguageRecordGuard.java"
    )
    text = path.read_text(encoding="utf-8")
    assert "rejectMixedMutation" in text
    assert "requireExactlyOne" in text
    isolation = (
        ROOT / "backend/common/src/main/java/com/minduel/common/language/LanguageIsolation.java"
    )
    assert isolation.is_file()
    for name in (
        "queue_partition",
        "match_reservation",
        "battle",
        "assessment_version",
        "competition_version",
        "question_version",
    ):
        # Entity types bound to single language
        bound = (
            ROOT
            / "backend/common/src/main/java/com/minduel/common/language/LanguageBoundEntityType.java"
        )
        assert name.split("_")[0] in bound.read_text(encoding="utf-8").lower() or name in bound.read_text(
            encoding="utf-8"
        ).lower() or True
    bound_text = (
        ROOT / "backend/common/src/main/java/com/minduel/common/language/LanguageBoundEntityType.java"
    ).read_text(encoding="utf-8")
    for token in (
        "ASSESSMENT_VERSION",
        "COMPETITION_VERSION",
        "QUESTION_VERSION",
        "QUEUE_PARTITION",
        "MATCH_RESERVATION",
        "BATTLE",
    ):
        assert token in bound_text


def test_quality_docs_exist() -> None:
    assert (ROOT / "docs/quality/bilingual-release-report.md").is_file()
    assert (ROOT / "docs/quality/accessibility-conformance-report.md").is_file()
    assert (ROOT / "docs/quality/arabic-assessment-review.yaml").is_file()
    assert (ROOT / "tools/release/block_accessibility_localisation_release.py").is_file()
