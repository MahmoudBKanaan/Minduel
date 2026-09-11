"""Tests for deterministic fixture builders (ticket 2167)."""

from __future__ import annotations

from builders import FixtureFactory, deterministic_uuid, synthetic_email, synthetic_token


def test_deterministic_uuid_stable() -> None:
    assert deterministic_uuid("x") == deterministic_uuid("x")
    assert deterministic_uuid("x") != deterministic_uuid("y")


def test_factory_en_and_ar_accounts_deterministic() -> None:
    en1 = FixtureFactory(seed="batch", language="en").account()
    en2 = FixtureFactory(seed="batch", language="en").account()
    ar = FixtureFactory(seed="batch", language="ar").account()
    assert en1.account_id == en2.account_id
    assert en1.language == "en"
    assert ar.language == "ar"
    assert en1.email.endswith("@fixtures.minduel.test")
    assert "gmail.com" not in en1.email


def test_vector_has_32_dimensions_in_range() -> None:
    vec = FixtureFactory(seed="vec").vector()
    assert len(vec.dimensions) == 32
    assert len(vec.confidence) == 32
    assert all(-1.0 <= d <= 1.0 for d in vec.dimensions)
    assert all(0.0 <= c <= 1.0 for c in vec.confidence)


def test_assessment_100_binary_answers() -> None:
    a = FixtureFactory(seed="asmt").assessment()
    assert a.item_count == 100
    assert len(a.answers) == 100
    assert set(a.answers) <= {0, 1}


def test_synthetic_tokens_not_jwt_production_shaped() -> None:
    tok = synthetic_token("s")
    assert tok.startswith("syn.test.token.")
    assert "eyJ" not in tok


def test_graph_links_entities() -> None:
    g = FixtureFactory(seed="graph", language="en").graph()
    assert g["session_a"].account_id == g["account_a"].account_id
    assert g["battle"].account_a == g["account_a"].account_id
    assert g["report"].reporter_id == g["account_a"].account_id
    assert g["privacy"].type == "DELETION"
    assert g["admin"].staff_email.endswith("@fixtures.minduel.test")


def test_email_lang_segment() -> None:
    assert ".en." in synthetic_email("a", "en")
    assert ".ar." in synthetic_email("a", "ar")
