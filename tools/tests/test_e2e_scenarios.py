"""Unit tests for E2E scenarios and staging runners (tickets 2191–2199)."""

from __future__ import annotations

import importlib.util
import json
import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
E2E = ROOT / "tests" / "e2e"
RUNNER = Path(__file__).resolve().parent / "run_e2e_scenario.py"

ALL_SCENARIOS = (
    "first-run-en",
    "first-run-ar",
    "random-match",
    "competition-match",
    "ten-round-all-fair",
    "three-strike-penalty",
    "five-strike-loss",
    "double-disqualification",
    "tie",
    "disconnect-reconnect",
    "disconnect-expiry",
    "report-block",
    "privacy-export",
    "account-deletion",
    "moderation-appeal",
    "maintenance-update",
)


def _load_runner():
    sys.path.insert(0, str(E2E))
    spec = importlib.util.spec_from_file_location("run_e2e_scenario", RUNNER)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


@pytest.fixture(scope="module")
def runner():
    return _load_runner()


def test_all_scenario_trees_exist():
    for name in ALL_SCENARIOS:
        assert (E2E / name / "scenario.yaml").is_file()
        assert (E2E / name / "maestro").is_dir()
        assert (E2E / name / "playwright").is_dir()
        assert (E2E / name / "appium").is_dir()


def test_first_run_en_covers_kb_steps(runner):
    data = runner.load_scenario(E2E / "first-run-en")
    assert data["scenario_id"] == "E2E-FIRST-RUN-EN"
    assert data["language"] == "en"
    ids = [s["id"] for s in data["steps"]]
    for required in (
        "language_en",
        "onboarding",
        "policies",
        "auth",
        "alias_avatar",
        "assessment_100",
        "vector_summary",
        "home",
    ):
        assert required in ids
    assess = next(s for s in data["steps"] if s["id"] == "assessment_100")
    assert assess["item_count"] == 100
    assert runner.validate_scenario(data) == []


def test_first_run_ar_rtl(runner):
    data = runner.load_scenario(E2E / "first-run-ar")
    assert data["language"] == "ar"
    assert data["rtl"] is True
    assert runner.validate_scenario(data) == []


def test_random_match_two_clients_and_four_recs(runner):
    data = runner.load_scenario(E2E / "random-match")
    assert data["clients"]["count"] == 2
    assert data["evidence"].get("staging_run_ticket") == "2196"
    ids = [s["id"] for s in data["steps"]]
    for required in (
        "join_random_queue",
        "reserve",
        "accept",
        "media_join",
        "four_recommendations",
        "common_vote",
        "battle_start",
    ):
        assert required in ids
    four = next(s for s in data["steps"] if s["id"] == "four_recommendations")
    assert four["expect"]["count"] == 4


def test_competition_match_exact_queue_direct_battle(runner):
    data = runner.load_scenario(E2E / "competition-match")
    assert data["scenario_id"] == "E2E-COMPETITION-MATCH"
    assert data["ticket"] == "2197"
    assert data["clients"]["count"] == 2
    assert data["evidence"].get("staging_run_ticket") == "2198"
    ids = [s["id"] for s in data["steps"]]
    for required in (
        "select_competition",
        "join_exact_queue",
        "reserve",
        "accept",
        "media_join",
        "direct_battle_start",
    ):
        assert required in ids
    assert runner.validate_scenario(data) == []
    assert (E2E / "competition-match" / "maestro" / "competition-match-client-a.yaml").is_file()
    assert (E2E / "competition-match" / "maestro" / "competition-match-client-b.yaml").is_file()


def test_ten_round_all_fair_path(runner):
    data = runner.load_scenario(E2E / "ten-round-all-fair")
    assert data["scenario_id"] == "E2E-TEN-ROUND-ALL-FAIR"
    assert data["ticket"] == "2199"
    assert data["clients"]["count"] == 2
    rounds = next(s for s in data["steps"] if s["id"] == "rounds_1_to_10")
    assert rounds["rounds"] == 10
    assert "both_select_fair" in rounds["per_round"]
    # expect is a list of marker strings in scenario.yaml (not a dict of booleans).
    assert "no_auto_loss" in rounds["expect"]
    result = next(s for s in data["steps"] if s["id"] == "result")
    assert "ordinary_winner" in result["expect"]
    assert runner.validate_scenario(data) == []


def test_plan_run_random_match_staging_evidence(runner, tmp_path: Path):
    """Ticket 2196: staging evidence package for random-match (plan mode)."""
    report = runner.run_scenario(
        "random-match",
        execute=False,
        evidence_root=tmp_path / "rm",
        staging_base_url="https://staging.minduel.invalid",
    )
    assert report["mode"] == "plan"
    assert report["ticket_staging_run"] == "2196"
    assert report["both_client_capture"] is True
    assert report["release_ok"] is True
    for name in (
        "screenshots.json",
        "client-events.json",
        "server-traces.json",
        "database-assertions.json",
        "run-report.json",
    ):
        assert (tmp_path / "rm" / name).is_file()
    shots = json.loads((tmp_path / "rm" / "screenshots.json").read_text(encoding="utf-8"))
    assert shots["both_clients"] is True
    assert "client-a" in shots["clients"] and "client-b" in shots["clients"]
    db = json.loads((tmp_path / "rm" / "database-assertions.json").read_text(encoding="utf-8"))
    assert db["forbids_raw_vector_and_tokens"] is True


def test_plan_run_competition_match_staging(runner, tmp_path: Path):
    """Ticket 2198: staging evidence package for competition-match (plan mode)."""
    report = runner.run_scenario(
        "competition-match",
        execute=False,
        evidence_root=tmp_path / "cm",
    )
    assert report["ticket_create"] == "2197"
    assert report["ticket_staging_run"] == "2198"
    assert report["both_client_capture"] is True
    assert report["release_ok"] is True
    assert (tmp_path / "cm" / "server-traces.json").is_file()
    backend = json.loads(
        (tmp_path / "cm" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    kinds = {e["kind"] for e in backend["events"]}
    assert "assert_competition_queue" in kinds
    assert "assert_direct_battle_start" in kinds


def test_plan_run_ten_round_all_fair_staging(runner, tmp_path: Path):
    """Ticket 2200: staging evidence package for ten-round-all-fair (plan mode)."""
    report = runner.run_scenario(
        "ten-round-all-fair",
        execute=False,
        evidence_root=tmp_path / "tr",
        staging_base_url="https://staging.minduel.invalid",
    )
    assert report["scenario_id"] == "E2E-TEN-ROUND-ALL-FAIR"
    assert report["ticket_create"] == "2199"
    assert report["ticket_staging_run"] == "2200"
    assert report["both_client_capture"] is True
    assert report["release_ok"] is True
    for name in (
        "screenshots.json",
        "client-events.json",
        "server-traces.json",
        "database-assertions.json",
        "run-report.json",
    ):
        assert (tmp_path / "tr" / name).is_file()
    backend = json.loads(
        (tmp_path / "tr" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    kinds = {e["kind"] for e in backend["events"]}
    assert "assert_ten_round_all_fair" in kinds
    shots = json.loads((tmp_path / "tr" / "screenshots.json").read_text(encoding="utf-8"))
    assert shots["both_clients"] is True
    assert shots.get("staging_run_ticket") == "2200"


def test_three_strike_penalty_scenario(runner):
    data = runner.load_scenario(E2E / "three-strike-penalty")
    assert data["scenario_id"] == "E2E-THREE-STRIKE-PENALTY"
    assert data["ticket"] == "2201"
    assert data["evidence"].get("staging_run_ticket") == "2202"
    ids = [s["id"] for s in data["steps"]]
    assert "three_unfair_against_scorer" in ids
    assert "result_penalty" in ids
    unfair = next(s for s in data["steps"] if s["id"] == "three_unfair_against_scorer")
    assert unfair["unfair_count"] == 3
    result = next(s for s in data["steps"] if s["id"] == "result_penalty")
    assert "strike_penalty_exactly_10" in result["expect"]
    assert runner.validate_scenario(data) == []


def test_plan_run_three_strike_staging(runner, tmp_path: Path):
    """Ticket 2202: staging evidence for three-strike-penalty (plan mode)."""
    report = runner.run_scenario(
        "three-strike-penalty",
        execute=False,
        evidence_root=tmp_path / "tsp",
    )
    assert report["ticket_create"] == "2201"
    assert report["ticket_staging_run"] == "2202"
    assert report["both_client_capture"] is True
    assert report["release_ok"] is True
    backend = json.loads(
        (tmp_path / "tsp" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    kinds = {e["kind"] for e in backend["events"]}
    assert "assert_three_strike_penalty" in kinds


def test_five_strike_loss_staging(runner, tmp_path: Path):
    """Ticket 2204: staging evidence for five-strike-loss (plan mode)."""
    data = runner.load_scenario(E2E / "five-strike-loss")
    assert data["scenario_id"] == "E2E-FIVE-STRIKE-LOSS"
    assert data["ticket"] == "2203"
    assert data["evidence"].get("staging_run_ticket") == "2204"
    unfair = next(s for s in data["steps"] if s["id"] == "five_unfair_against_scorer")
    assert unfair["unfair_count"] == 5
    report = runner.run_scenario(
        "five-strike-loss",
        execute=False,
        evidence_root=tmp_path / "fsl",
        staging_base_url="https://staging.minduel.invalid",
    )
    assert report["ticket_create"] == "2203"
    assert report["ticket_staging_run"] == "2204"
    assert report["both_client_capture"] is True
    assert report["release_ok"] is True
    for name in (
        "screenshots.json",
        "client-events.json",
        "server-traces.json",
        "database-assertions.json",
    ):
        assert (tmp_path / "fsl" / name).is_file()
    backend = json.loads(
        (tmp_path / "fsl" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    kinds = {e["kind"] for e in backend["events"]}
    assert "assert_five_strike_auto_loss" in kinds
    shots = json.loads((tmp_path / "fsl" / "screenshots.json").read_text(encoding="utf-8"))
    assert shots.get("staging_run_ticket") == "2204"


def test_double_disqualification_create_and_staging(runner, tmp_path: Path):
    """Tickets 2205–2206."""
    data = runner.load_scenario(E2E / "double-disqualification")
    assert data["scenario_id"] == "E2E-DOUBLE-DISQUALIFICATION"
    assert data["ticket"] == "2205"
    assert data["evidence"].get("staging_run_ticket") == "2206"
    mutual = next(s for s in data["steps"] if s["id"] == "mutual_five_strikes")
    assert mutual["unfair_each"] == 5
    result = next(s for s in data["steps"] if s["id"] == "result_double_dq")
    assert "no_experience_either_participant" in result["expect"]
    assert runner.validate_scenario(data) == []
    report = runner.run_scenario(
        "double-disqualification",
        execute=False,
        evidence_root=tmp_path / "ddq",
    )
    assert report["ticket_create"] == "2205"
    assert report["ticket_staging_run"] == "2206"
    assert report["release_ok"] is True
    backend = json.loads(
        (tmp_path / "ddq" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    assert "assert_double_disqualification" in {e["kind"] for e in backend["events"]}


def test_tie_create_and_staging(runner, tmp_path: Path):
    """Tickets 2207–2208."""
    data = runner.load_scenario(E2E / "tie")
    assert data["scenario_id"] == "E2E-TIE"
    assert data["ticket"] == "2207"
    assert data["evidence"].get("staging_run_ticket") == "2208"
    result = next(s for s in data["steps"] if s["id"] == "result_tie")
    assert "experience_zero_both" in result["expect"]
    assert runner.validate_scenario(data) == []
    report = runner.run_scenario("tie", execute=False, evidence_root=tmp_path / "tie")
    assert report["ticket_staging_run"] == "2208"
    assert report["both_client_capture"] is True
    assert report["release_ok"] is True
    backend = json.loads(
        (tmp_path / "tie" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    assert "assert_tie_zero_experience" in {e["kind"] for e in backend["events"]}


def test_disconnect_reconnect_staging(runner, tmp_path: Path):
    """Tickets 2209 create / 2210 staging."""
    data = runner.load_scenario(E2E / "disconnect-reconnect")
    assert data["scenario_id"] == "E2E-DISCONNECT-RECONNECT"
    assert data["ticket"] == "2209"
    assert data["evidence"].get("staging_run_ticket") == "2210"
    loss = next(s for s in data["steps"] if s["id"] == "network_loss")
    assert loss["within_grace"] is True
    assert "snapshot_replay" in [s["id"] for s in data["steps"]]
    assert runner.validate_scenario(data) == []
    report = runner.run_scenario(
        "disconnect-reconnect",
        execute=False,
        evidence_root=tmp_path / "dcr",
        staging_base_url="https://staging.minduel.invalid",
    )
    assert report["ticket_create"] == "2209"
    assert report["ticket_staging_run"] == "2210"
    assert report["both_client_capture"] is True
    assert report["release_ok"] is True
    for name in (
        "screenshots.json",
        "client-events.json",
        "server-traces.json",
        "database-assertions.json",
    ):
        assert (tmp_path / "dcr" / name).is_file()
    backend = json.loads(
        (tmp_path / "dcr" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    assert "assert_disconnect_reconnect" in {e["kind"] for e in backend["events"]}
    shots = json.loads((tmp_path / "dcr" / "screenshots.json").read_text(encoding="utf-8"))
    assert shots.get("staging_run_ticket") == "2210"


def test_disconnect_expiry_create_and_staging(runner, tmp_path: Path):
    """Tickets 2211–2212."""
    data = runner.load_scenario(E2E / "disconnect-expiry")
    assert data["scenario_id"] == "E2E-DISCONNECT-EXPIRY"
    assert data["ticket"] == "2211"
    assert data["evidence"].get("staging_run_ticket") == "2212"
    loss = next(s for s in data["steps"] if s["id"] == "network_loss_beyond_grace")
    assert loss["within_grace"] is False
    term = next(s for s in data["steps"] if s["id"] == "configured_termination")
    assert "experience_zero_forfeit" in term["expect"]
    assert runner.validate_scenario(data) == []
    report = runner.run_scenario(
        "disconnect-expiry",
        execute=False,
        evidence_root=tmp_path / "dex",
    )
    assert report["ticket_create"] == "2211"
    assert report["ticket_staging_run"] == "2212"
    assert report["release_ok"] is True
    backend = json.loads(
        (tmp_path / "dex" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    assert "assert_disconnect_expiry" in {e["kind"] for e in backend["events"]}


def test_report_block_create_and_staging(runner, tmp_path: Path):
    """Tickets 2213–2214."""
    data = runner.load_scenario(E2E / "report-block")
    assert data["scenario_id"] == "E2E-REPORT-BLOCK"
    assert data["ticket"] == "2213"
    assert data["evidence"].get("staging_run_ticket") == "2214"
    ids = [s["id"] for s in data["steps"]]
    for required in ("leave_for_safety", "report", "block", "no_future_match"):
        assert required in ids
    assert runner.validate_scenario(data) == []
    report = runner.run_scenario(
        "report-block",
        execute=False,
        evidence_root=tmp_path / "rb",
    )
    assert report["ticket_create"] == "2213"
    assert report["ticket_staging_run"] == "2214"
    assert report["both_client_capture"] is True
    assert report["release_ok"] is True
    backend = json.loads(
        (tmp_path / "rb" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    assert "assert_report_and_block" in {e["kind"] for e in backend["events"]}
    assert (E2E / "report-block" / "maestro" / "report-block-client-a.yaml").is_file()


def test_privacy_export_create_and_staging(runner, tmp_path: Path):
    """Tickets 2215–2216."""
    data = runner.load_scenario(E2E / "privacy-export")
    assert data["scenario_id"] == "E2E-PRIVACY-EXPORT"
    assert data["ticket"] == "2215"
    assert data["evidence"].get("staging_run_ticket") == "2216"
    ids = [s["id"] for s in data["steps"]]
    for required in ("request_export", "build_export", "download_export", "expire_export"):
        assert required in ids
    assert runner.validate_scenario(data) == []
    report = runner.run_scenario(
        "privacy-export",
        execute=False,
        evidence_root=tmp_path / "pe",
        staging_base_url="https://staging.minduel.invalid",
    )
    assert report["ticket_create"] == "2215"
    assert report["ticket_staging_run"] == "2216"
    assert report["release_ok"] is True
    for name in (
        "screenshots.json",
        "client-events.json",
        "server-traces.json",
        "database-assertions.json",
    ):
        assert (tmp_path / "pe" / name).is_file()
    backend = json.loads(
        (tmp_path / "pe" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    assert "assert_privacy_export_lifecycle" in {e["kind"] for e in backend["events"]}


def test_account_deletion_create_and_staging(runner, tmp_path: Path):
    """Tickets 2217–2218."""
    data = runner.load_scenario(E2E / "account-deletion")
    assert data["scenario_id"] == "E2E-ACCOUNT-DELETION"
    assert data["ticket"] == "2217"
    assert data["evidence"].get("staging_run_ticket") == "2218"
    ids = [s["id"] for s in data["steps"]]
    for required in (
        "request_deletion",
        "revoke_sessions",
        "clear_queues_stores",
        "status_completion",
    ):
        assert required in ids
    assert runner.validate_scenario(data) == []
    report = runner.run_scenario(
        "account-deletion",
        execute=False,
        evidence_root=tmp_path / "ad",
    )
    assert report["ticket_create"] == "2217"
    assert report["ticket_staging_run"] == "2218"
    assert report["release_ok"] is True
    backend = json.loads(
        (tmp_path / "ad" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    assert "assert_account_deletion_lifecycle" in {e["kind"] for e in backend["events"]}


def test_moderation_appeal_staging(runner, tmp_path: Path):
    """Tickets 2219 create / 2220 staging."""
    data = runner.load_scenario(E2E / "moderation-appeal")
    assert data["scenario_id"] == "E2E-MODERATION-APPEAL"
    assert data["ticket"] == "2219"
    assert data["evidence"].get("staging_run_ticket") == "2220"
    ids = [s["id"] for s in data["steps"]]
    for required in (
        "report",
        "moderator_action",
        "user_notice",
        "appeal",
        "independent_decision",
    ):
        assert required in ids
    assert runner.validate_scenario(data) == []
    report = runner.run_scenario(
        "moderation-appeal",
        execute=False,
        evidence_root=tmp_path / "ma",
        staging_base_url="https://staging.minduel.invalid",
    )
    assert report["ticket_create"] == "2219"
    assert report["ticket_staging_run"] == "2220"
    assert report["both_client_capture"] is True
    assert report["release_ok"] is True
    for name in (
        "screenshots.json",
        "client-events.json",
        "server-traces.json",
        "database-assertions.json",
    ):
        assert (tmp_path / "ma" / name).is_file()
    backend = json.loads(
        (tmp_path / "ma" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    assert "assert_moderation_appeal_lifecycle" in {e["kind"] for e in backend["events"]}
    shots = json.loads((tmp_path / "ma" / "screenshots.json").read_text(encoding="utf-8"))
    assert shots.get("staging_run_ticket") == "2220"


def test_maintenance_update_create_and_staging(runner, tmp_path: Path):
    """Tickets 2221–2222."""
    data = runner.load_scenario(E2E / "maintenance-update")
    assert data["scenario_id"] == "E2E-MAINTENANCE-UPDATE"
    assert data["ticket"] == "2221"
    assert data["evidence"].get("staging_run_ticket") == "2222"
    ids = [s["id"] for s in data["steps"]]
    for required in (
        "partial_maintenance",
        "below_minimum_protocol",
        "minimum_protocol_ok",
    ):
        assert required in ids
    assert runner.validate_scenario(data) == []
    report = runner.run_scenario(
        "maintenance-update",
        execute=False,
        evidence_root=tmp_path / "mu",
    )
    assert report["ticket_create"] == "2221"
    assert report["ticket_staging_run"] == "2222"
    assert report["release_ok"] is True
    backend = json.loads(
        (tmp_path / "mu" / "backend" / "backend-control.json").read_text(encoding="utf-8")
    )
    assert "assert_maintenance_and_protocol_routing" in {e["kind"] for e in backend["events"]}


def test_redaction_blocks_jwt():
    sys.path.insert(0, str(E2E))
    from common.redaction import assert_no_sensitive_payload, redact_text

    assert "[REDACTED]" in redact_text("Authorization: Bearer abc.def.ghi")
    with pytest.raises(AssertionError):
        assert_no_sensitive_payload("eyJhbGciOiJIUzI1NiJ9.aaa.bbb")


def test_cli_plan_new_scenarios(runner, tmp_path: Path):
    for scenario in (
        "random-match",
        "competition-match",
        "ten-round-all-fair",
        "three-strike-penalty",
        "five-strike-loss",
        "double-disqualification",
        "tie",
        "disconnect-reconnect",
        "disconnect-expiry",
        "report-block",
        "privacy-export",
        "account-deletion",
        "moderation-appeal",
        "maintenance-update",
    ):
        code = runner.main([scenario, "--evidence-dir", str(tmp_path / scenario)])
        assert code == 0
