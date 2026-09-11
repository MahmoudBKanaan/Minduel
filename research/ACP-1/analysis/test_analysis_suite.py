"""Unit tests for ACP-1 analysis modules (tickets 2364–2368)."""

from __future__ import annotations

import math
import sys
from pathlib import Path

import pytest

HERE = Path(__file__).resolve().parent
if str(HERE) not in sys.path:
    sys.path.insert(0, str(HERE))

from baseline_matching import analyse_baselines  # noqa: E402
from common import (  # noqa: E402
    ANALYSIS_SEED,
    affinity_similarity,
    build_synthetic_cohort,
    cronbach_alpha,
    interests_only_similarity,
    pearson,
)
from descriptives import analyse_descriptives  # noqa: E402
from dif_equivalence import analyse_dif, mantel_haenszel_dif  # noqa: E402
from fairness_proxy import (  # noqa: E402
    PROHIBITED_STRATA_KEYS,
    UNAVAILABLE_PROTECTED_ATTRIBUTES,
    analyse_fairness_proxy,
    assert_no_prohibited_fields,
)
from item_psychometrics import (  # noqa: E402
    analyse_item_psychometrics,
    item_discrimination,
    local_dependence,
    retest_correlation,
)
from predictive_validation import analyse_predictive  # noqa: E402
from response_styles import (  # noqa: E402
    acquiescence_and_one_sided,
    analyse_response_styles,
    contradiction_rates,
    position_bias,
)
from run_all import run_all  # noqa: E402


@pytest.fixture(scope="module")
def cohort():
    return build_synthetic_cohort(n_per_language=24, n_items=12, seed=ANALYSIS_SEED)


def test_synthetic_cohort_has_en_and_ar(cohort) -> None:
    langs = {p["language"] for p in cohort.participants}
    assert langs == {"en", "ar"}
    assert cohort.pairs


def test_descriptives_completion_and_item_frequency(cohort) -> None:
    report = analyse_descriptives(cohort.participants)
    assert report["n_participants"] == len(cohort.participants)
    assert "en" in report["by_language"]
    assert "ar" in report["by_language"]
    assert report["by_language"]["en"]["item_frequency"]
    assert 0.0 <= report["completion_rate"] <= 1.0


def test_item_psychometrics_discrimination_reliability_dependence(cohort) -> None:
    report = analyse_item_psychometrics(cohort.participants, cohort.meta["item_ids"])
    assert report["discrimination"]
    assert "point_biserial_rest" in report["discrimination"][0]
    assert "cronbach_alpha_all_items" in report["reliability"]
    assert "flagged_pairs" in report["local_dependence"]
    assert report["dimensionality_proxy"]["status"] in {"ok", "insufficient_data"}


def test_cronbach_alpha_perfect_items() -> None:
    # identical items → alpha ~ 1
    matrix = [[1.0, 1.0, 1.0], [0.0, 0.0, 0.0], [1.0, 1.0, 1.0], [0.0, 0.0, 0.0]]
    a = cronbach_alpha(matrix)
    assert a == pytest.approx(1.0)


def test_test_retest_self_correlation(cohort) -> None:
    completed = [p for p in cohort.participants if p.get("vector")]
    report = retest_correlation(completed, completed)
    assert report["n_paired"] == len(completed)
    assert report["mean_vector_pearson"] == pytest.approx(1.0)


def test_response_styles_position_acquiescence_contradiction(cohort) -> None:
    report = analyse_response_styles(cohort.participants, cohort.meta["consistency_pairs"])
    overall = report["overall"]
    assert "by_ordinal" in overall["position_bias"]
    assert "rate_one_sided" in overall["acquiescence_one_sided"]
    assert "mean_person_contradiction_rate" in overall["contradictions"]
    # forced one-sided participants exist in synthetic generator
    assert overall["acquiescence_one_sided"]["n_one_sided_flagged"] >= 1


def test_contradiction_same_pair_detects_disagreement() -> None:
    participants = [
        {
            "completion_status": "completed",
            "responses": [
                {"item_id": "a", "answer_value": 1, "ordinal": 1},
                {"item_id": "b", "answer_value": -1, "ordinal": 2},
            ],
        }
    ]
    pairs = [{"first": "a", "second": "b", "relation": "SAME", "weight": 1.0}]
    r = contradiction_rates(participants, pairs)
    assert r["mean_person_contradiction_rate"] == pytest.approx(1.0)


def test_position_bias_empty_safe() -> None:
    assert position_bias([])["status"] == "empty"


def test_dif_runs_for_both_languages(cohort) -> None:
    report = analyse_dif(cohort.participants, cohort.meta["item_ids"])
    assert report["n_en_completed"] > 0
    assert report["n_ar_completed"] > 0
    assert isinstance(report["dif_items"], list)
    assert "measurement_equivalence_proxy" in report


def test_mantel_haenszel_structure() -> None:
    # en prefers +1 on item0, ar prefers -1
    en = [[1.0, 1.0], [1.0, -1.0], [1.0, 1.0], [1.0, -1.0]]
    ar = [[-1.0, 1.0], [-1.0, -1.0], [-1.0, 1.0], [-1.0, -1.0]]
    out = mantel_haenszel_dif(en, ar, ["i1", "i2"], n_strata=2)
    assert len(out) == 2
    assert "mantel_haenszel_or" in out[0]


def test_predictive_validation_held_out(cohort) -> None:
    report = analyse_predictive(cohort.pairs, held_out_only=True)
    assert report["held_out_only"] is True
    assert report["n_held_out"] >= 1
    assert "corr_similarity_completion" in report["overall"]
    assert report["excludes_medical_outcomes"] is True


def test_baseline_matching_three_methods(cohort) -> None:
    report = analyse_baselines(cohort.pairs, participants=cohort.participants, seed=ANALYSIS_SEED)
    names = {m["matcher"] for m in report["methods"]}
    assert names == {"affinity_confidence_aware", "interests_only", "random_baseline"}
    assert len(report["rank_by_completion_association"]) == 3


def test_interests_only_uses_dims_23_to_30() -> None:
    va = [0.0] * 32
    vb = [0.0] * 32
    va[22] = 1.0
    vb[22] = 1.0
    assert interests_only_similarity(va, vb) == pytest.approx(1.0)
    # non-interest dims ignored
    va2 = [1.0] * 32
    vb2 = [-1.0] * 32
    for i in range(22, 30):
        va2[i] = 0.5
        vb2[i] = 0.5
    assert interests_only_similarity(va2, vb2) == pytest.approx(1.0)


def test_affinity_similarity_confidence_weighted() -> None:
    va = [1.0] + [0.0] * 31
    vb = [1.0] + [0.0] * 31
    ca = [1.0] + [0.0] * 31
    cb = [1.0] + [0.0] * 31
    assert affinity_similarity(va, vb, ca, cb) == pytest.approx(1.0)


def test_run_all_writes_manifest(tmp_path: Path) -> None:
    manifest = run_all(tmp_path, synthetic=True, seed=ANALYSIS_SEED)
    assert (tmp_path / "manifest.json").is_file()
    for name in (
        "descriptives",
        "item_psychometrics",
        "response_styles",
        "dif_equivalence",
        "fairness_proxy",
        "predictive_validation",
        "baseline_matching",
    ):
        assert (tmp_path / f"{name}.json").is_file()
    assert manifest["non_diagnostic"] is True


def test_pearson_known_value() -> None:
    x = [1.0, 2.0, 3.0, 4.0]
    y = [2.0, 4.0, 6.0, 8.0]
    assert pearson(x, y) == pytest.approx(1.0)
    assert math.isnan(pearson([1.0], [1.0]))


def test_item_discrimination_and_local_dependence_api(cohort) -> None:
    from common import response_matrix, iter_completed

    completed = list(iter_completed(cohort.participants))
    matrix = response_matrix(completed, cohort.meta["item_ids"])
    disc = item_discrimination(matrix, cohort.meta["item_ids"])
    assert len(disc) == len(cohort.meta["item_ids"])
    ld = local_dependence(matrix, cohort.meta["item_ids"], threshold=0.99)
    assert "n_flagged" in ld


def test_acquiescence_flags_all_a() -> None:
    p = {
        "completion_status": "completed",
        "research_participant_id": "x",
        "responses": [
            {"item_id": f"i{i}", "answer_value": 1, "answer_label": "A", "ordinal": i}
            for i in range(1, 11)
        ],
    }
    r = acquiescence_and_one_sided([p], one_sided_threshold=0.9)
    assert r["n_one_sided_flagged"] == 1


def test_fairness_proxy_uses_only_allowed_strata(cohort) -> None:
    participants = []
    for i, p in enumerate(cohort.participants):
        q = dict(p)
        q["age_band"] = "25-34"
        q["region_band"] = "SA"
        q["matching_eligible"] = True
        participants.append(q)
    report = analyse_fairness_proxy(participants, cohort.pairs, min_cell=5)
    assert report["status"] == "ok"
    assert report["prohibited_fields_found"] == []
    assert report["language_strata"]["strata_key"] == "language"
    assert "unavailable_protected_attributes" in report
    assert len(UNAVAILABLE_PROTECTED_ATTRIBUTES) >= 4
    assert "gender" in PROHIBITED_STRATA_KEYS


def test_fairness_proxy_rejects_prohibited_attribute_columns() -> None:
    rows = [{"language": "en", "gender": "x", "completion_status": "completed"}]
    assert "gender" in assert_no_prohibited_fields(rows)
    report = analyse_fairness_proxy(rows, min_cell=1)
    assert report["status"] == "rejected_prohibited_fields"
