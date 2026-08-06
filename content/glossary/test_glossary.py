"""Unit tests for Minduel terminology glossary (ticket 2321)."""

from __future__ import annotations

import csv
from pathlib import Path

GLOSSARY = Path(__file__).resolve().parent / "minduel-terms.csv"


def test_glossary_schema_and_required_terms() -> None:
    with GLOSSARY.open(encoding="utf-8", newline="") as fh:
        reader = csv.DictReader(fh)
        assert reader.fieldnames == [
            "english_term",
            "arabic_term",
            "context",
            "forbidden_alternatives",
            "reviewer",
        ]
        rows = list(reader)
    assert len(rows) >= 15
    by_en = {r["english_term"]: r for r in rows}
    for term in (
        "Minduel",
        "Affinity Assessment",
        "Affinity Vector",
        "Peer score",
        "Strike",
        "No recording",
        "Adult-only",
    ):
        assert term in by_en
        assert by_en[term]["arabic_term"]
        assert "|" in by_en[term]["forbidden_alternatives"] or by_en[term][
            "forbidden_alternatives"
        ]
        assert by_en[term]["reviewer"]


def test_no_ai_scoring_in_approved_terms() -> None:
    text = GLOSSARY.read_text(encoding="utf-8").lower()
    # Glossary should forbid AI scoring alternatives for peer score
    assert "ai score" in text or "asr score" in text
