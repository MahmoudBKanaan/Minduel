import importlib.util
from pathlib import Path

import pytest

SPEC = importlib.util.spec_from_file_location(
    "evaluate_security_findings", Path(__file__).with_name("evaluate_security_findings.py")
)
MODULE = importlib.util.module_from_spec(SPEC)
assert SPEC.loader is not None
SPEC.loader.exec_module(MODULE)
evaluate = MODULE.evaluate


def finding(identifier="F-1", severity="HIGH", exploitability="EXPLOITABLE", **extra):
    return {"id": identifier, "severity": severity, "exploitability": exploitability, **extra}


@pytest.mark.parametrize("severity", ["HIGH", "CRITICAL"])
@pytest.mark.parametrize("exploitability", ["EXPLOITABLE", "UNKNOWN"])
def test_exploitable_or_unknown_high_critical_fails_closed(severity, exploitability):
    result = evaluate({"findings": [finding(severity=severity, exploitability=exploitability)]})
    assert result["outcome"] == "FAIL"
    assert result["blockingFindingIds"] == ["F-1"]


def test_not_exploitable_high_and_medium_do_not_block():
    result = evaluate({"findings": [
        finding("F-1", "HIGH", "NOT_EXPLOITABLE"),
        finding("F-2", "MEDIUM", "EXPLOITABLE"),
    ]})
    assert result["outcome"] == "PASS"


def test_risk_acceptance_does_not_override_exploitable_high_gate():
    acceptance = {
        "owner": "Security Owner",
        "approver": "Independent Risk Approver",
        "rationale": "Release-specific decision",
        "expiry": "2026-08-01",
        "compensatingControls": ["Feature disabled"],
    }
    assert evaluate({"findings": [finding(riskAcceptance=acceptance)]})["outcome"] == "FAIL"


def test_rejects_duplicate_or_invalid_findings():
    with pytest.raises(ValueError):
        evaluate({"findings": [finding(), finding()]})
    with pytest.raises(ValueError):
        evaluate({"findings": [finding(severity="SEVERE")]})
