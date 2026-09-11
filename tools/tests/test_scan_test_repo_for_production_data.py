"""Tests for production-data scanner (ticket 2168)."""

from __future__ import annotations

from pathlib import Path

from scan_test_repo_for_production_data import scan_roots, scan_text

HERE = Path(__file__).resolve().parent


def test_allows_fixture_emails() -> None:
    text = 'email = "user.en.abc@fixtures.minduel.test"'
    assert scan_text(Path("x.py"), text) == []


def test_rejects_gmail() -> None:
    text = 'email = "real.person@gmail.com"'
    findings = scan_text(Path("x.py"), text)
    assert any("email" in f for f in findings)


def test_rejects_jwt_and_bearer() -> None:
    jwt = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.signaturepartxx"
    assert scan_text(Path("t.py"), f"token={jwt}")
    assert scan_text(Path("t.py"), "Authorization: Bearer abcdefghijklmnopqrstuvwxyz0123456789")


def test_rejects_production_report_marker() -> None:
    assert scan_text(Path("r.py"), "production report note: user said something harmful")


def test_scan_synthetic_datasets_clean() -> None:
    roots = [
        HERE.parents[1] / "tests" / "datasets" / "synthetic",
        HERE.parents[1] / "tests" / "fixtures",
    ]
    findings = scan_roots(roots)
    assert findings == [], findings[:5]
