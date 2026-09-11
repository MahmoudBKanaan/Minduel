from datetime import datetime, timedelta, timezone
from pathlib import Path

from tools.release.validate_capacity_report import main, validate_capacity_report


NOW = datetime(2026, 7, 26, 12, 0, tzinfo=timezone.utc)


def policy():
    return {
        "validity_days": 90,
        "required_approval_roles": ["Engineering", "Operations"],
        "intended_launch_envelope": {
            "peak_websocket_connections": 20_000,
            "peak_concurrent_battles": 2_000,
        },
    }


def report():
    return {
        "status": "APPROVED",
        "outcome": "PASS",
        "measured_at": NOW.isoformat().replace("+00:00", "Z"),
        "build_digest": "sha256:" + ("a" * 64),
        "tested_capacity": {
            "peak_websocket_connections": 20_000,
            "peak_concurrent_battles": 2_500,
        },
        "approvals": [
            {"role": "Engineering", "approver": "engineer@example.invalid", "decision": "APPROVE"},
            {"role": "Operations", "approver": "operator@example.invalid", "decision": "APPROVE"},
        ],
    }


def test_current_approved_report_at_or_above_envelope_passes():
    assert validate_capacity_report(report(), policy(), now=NOW) == []


def test_absent_report_fails_closed(tmp_path: Path):
    policy_path = tmp_path / "policy.yaml"
    policy_path.write_text(
        "validity_days: 90\nrequired_approval_roles: [Engineering]\n"
        "intended_launch_envelope: {peak_websocket_connections: 20000}\n",
        encoding="utf-8",
    )
    assert main([
        "--report", str(tmp_path / "missing.yaml"),
        "--policy", str(policy_path),
        "--evidence-root", str(tmp_path),
    ]) == 1


def test_stale_report_fails():
    candidate = report()
    candidate["measured_at"] = (NOW - timedelta(days=91)).isoformat()
    errors = validate_capacity_report(candidate, policy(), now=NOW)
    assert any("older than" in error for error in errors)


def test_unapproved_report_fails():
    candidate = report()
    candidate["status"] = "DRAFT"
    candidate["approvals"][1]["decision"] = "PENDING"
    errors = validate_capacity_report(candidate, policy(), now=NOW)
    assert any("APPROVED" in error for error in errors)
    assert any("Operations" in error for error in errors)


def test_capacity_below_launch_envelope_fails():
    candidate = report()
    candidate["tested_capacity"]["peak_concurrent_battles"] = 1_999
    errors = validate_capacity_report(candidate, policy(), now=NOW)
    assert any("peak_concurrent_battles=1999 < 2000" in error for error in errors)


def test_report_path_must_remain_inside_evidence_root(tmp_path: Path):
    outside = tmp_path.parent / "capacity-report.yaml"
    assert main([
        "--report", str(outside),
        "--policy", str(tmp_path / "unused.yaml"),
        "--evidence-root", str(tmp_path),
    ]) == 1
