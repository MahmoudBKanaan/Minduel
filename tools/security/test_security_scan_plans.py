from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[2]


def load(name):
    return yaml.safe_load((ROOT / "config" / "security" / name).read_text(encoding="utf-8"))


def test_static_plan_has_all_mandatory_scans_and_fail_closed_gate():
    plan = load("static-scan-plan.yaml")
    assert {scan["id"] for scan in plan["scans"]} == {
        "sast", "dependency", "secrets", "container", "iac", "mobile-static"
    }
    assert plan["releasePolicy"]["failSeverities"] == ["CRITICAL", "HIGH"]
    assert plan["releasePolicy"]["unknownExploitability"] == "EXPLOITABLE"
    assert all(scan.get("version") for scan in plan["scans"])


def test_dast_plan_covers_kb_categories_and_cannot_target_production():
    plan = load("dast-plan.yaml")
    assert set(plan["coverage"]) == {
        "authentication", "authorisation", "injection", "headers", "cors", "csrf", "rateLimits", "errorLeakage"
    }
    assert plan["safety"]["forbidProduction"] is True
    assert plan["safety"]["syntheticAccountsOnly"] is True
    assert plan["gate"]["failSeverities"] == ["CRITICAL", "HIGH"]
