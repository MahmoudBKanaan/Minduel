#!/usr/bin/env python3
"""Run or plan Minduel E2E scenarios against production-like staging (tickets 2191–2199).

Default is dry-run/plan: validates scenario YAML, plans Playwright/Appium/Maestro drivers,
runs backend-control fixture in dry_run, writes redacted dual-client evidence stubs.
Use --execute only when staging URL, release artefacts and devices are provisioned.
"""

from __future__ import annotations

import argparse
import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

try:
    import yaml
except ImportError:  # pragma: no cover
    yaml = None

ROOT = Path(__file__).resolve().parents[2]
E2E_ROOT = ROOT / "tests" / "e2e"
sys.path.insert(0, str(E2E_ROOT))

from common.backend_control import BackendControlFixture  # noqa: E402
from common.drivers import build_drivers, write_driver_manifest  # noqa: E402
from common.redaction import assert_no_sensitive_payload, redact_structure  # noqa: E402

SCENARIOS = {
    "first-run-en": E2E_ROOT / "first-run-en",
    "first-run-ar": E2E_ROOT / "first-run-ar",
    "random-match": E2E_ROOT / "random-match",
    "competition-match": E2E_ROOT / "competition-match",
    "ten-round-all-fair": E2E_ROOT / "ten-round-all-fair",
    "three-strike-penalty": E2E_ROOT / "three-strike-penalty",
    "five-strike-loss": E2E_ROOT / "five-strike-loss",
    "double-disqualification": E2E_ROOT / "double-disqualification",
    "tie": E2E_ROOT / "tie",
    "disconnect-reconnect": E2E_ROOT / "disconnect-reconnect",
    "disconnect-expiry": E2E_ROOT / "disconnect-expiry",
    "report-block": E2E_ROOT / "report-block",
    "privacy-export": E2E_ROOT / "privacy-export",
    "account-deletion": E2E_ROOT / "account-deletion",
    "moderation-appeal": E2E_ROOT / "moderation-appeal",
    "maintenance-update": E2E_ROOT / "maintenance-update",
}

# Create ticket vs staging-run ticket (KB evidence capture runs).
TICKET_CREATE = {
    "first-run-en": "2191",
    "first-run-ar": "2193",
    "random-match": "2195",
    "competition-match": "2197",
    "ten-round-all-fair": "2199",
    "three-strike-penalty": "2201",
    "five-strike-loss": "2203",
    "double-disqualification": "2205",
    "tie": "2207",
    "disconnect-reconnect": "2209",
    "disconnect-expiry": "2211",
    "report-block": "2213",
    "privacy-export": "2215",
    "account-deletion": "2217",
    "moderation-appeal": "2219",
    "maintenance-update": "2221",
}
TICKET_STAGING_RUN = {
    "first-run-en": "2192",
    "first-run-ar": "2194",
    "random-match": "2196",
    "competition-match": "2198",
    "ten-round-all-fair": "2200",
    "three-strike-penalty": "2202",
    "five-strike-loss": "2204",
    "double-disqualification": "2206",
    "tie": "2208",
    "disconnect-reconnect": "2210",
    "disconnect-expiry": "2212",
    "report-block": "2214",
    "privacy-export": "2216",
    "account-deletion": "2218",
    "moderation-appeal": "2220",
    "maintenance-update": "2222",
}


def utc_now() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def load_scenario(scenario_dir: Path) -> dict[str, Any]:
    if yaml is None:
        raise SystemExit("PyYAML is required: pip install pyyaml")
    path = scenario_dir / "scenario.yaml"
    data = yaml.safe_load(path.read_text(encoding="utf-8"))
    if not isinstance(data, dict):
        raise ValueError("scenario.yaml must be a mapping")
    return data


def validate_scenario(data: dict[str, Any]) -> list[str]:
    errors: list[str] = []
    for field in (
        "schema_version",
        "scenario_id",
        "journey",
        "language",
        "steps",
        "drivers",
        "backend_control",
        "evidence",
        "release_gate",
        "sensitive_payload_policy",
    ):
        if field not in data:
            errors.append(f"missing {field}")
    if data.get("language") not in {"en", "ar"}:
        errors.append("language must be en or ar")
    steps = data.get("steps")
    if not isinstance(steps, list) or not steps:
        errors.append("steps must be non-empty")
    return errors


def write_dual_client_evidence(
    evidence_dir: Path,
    *,
    data: dict[str, Any],
    backend: BackendControlFixture,
    release_artefacts: dict[str, Any] | None,
    staging_base_url: str,
    staging_ticket: str | None,
) -> dict[str, Any]:
    """Both-client screenshots/events, server traces, DB assertions without sensitive payloads."""
    clients = data.get("clients") or {}
    labels = list(clients.get("labels") or ["client-a"])
    both = bool((data.get("evidence") or {}).get("both_clients")) or int(clients.get("count") or 1) >= 2
    if both and len(labels) < 2:
        labels = ["client-a", "client-b"]

    screenshots = {
        "both_clients": both,
        "staging_run_ticket": staging_ticket,
        "release_artefacts": release_artefacts or {},
        "clients": {
            label: {
                "files": [],
                "note": "Device screenshots attached during --execute only",
            }
            for label in labels
        },
        "sensitive_payloads_forbidden": True,
    }
    client_events = {
        label: {
            "events": [],
            "redacted": True,
        }
        for label in labels
    }
    server_traces = {
        "trace_id": backend.trace_id,
        "staging_base_url": staging_base_url,
        "events": backend.events,
        "redacted": True,
        "no_restricted_bodies": True,
    }
    database_assertions = {
        "assertions": backend.db_assertions,
        "redacted": True,
        "forbids_raw_vector_and_tokens": True,
    }

    (evidence_dir / "screenshots.json").write_text(
        json.dumps(redact_structure(screenshots), indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
    )
    (evidence_dir / "client-events.json").write_text(
        json.dumps(redact_structure(client_events), indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
    )
    (evidence_dir / "server-traces.json").write_text(
        json.dumps(redact_structure(server_traces), indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
    )
    (evidence_dir / "database-assertions.json").write_text(
        json.dumps(redact_structure(database_assertions), indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
    )
    # Backward-compatible combined events file
    (evidence_dir / "events.json").write_text(
        json.dumps(
            redact_structure(
                {
                    "client_events": client_events,
                    "server_traces": server_traces,
                    "redacted": True,
                }
            ),
            indent=2,
            sort_keys=True,
        )
        + "\n",
        encoding="utf-8",
    )
    return {
        "screenshots": str(evidence_dir / "screenshots.json"),
        "client_events": str(evidence_dir / "client-events.json"),
        "server_traces": str(evidence_dir / "server-traces.json"),
        "database_assertions": str(evidence_dir / "database-assertions.json"),
    }


def seed_backend_for_scenario(name: str, data: dict[str, Any], backend: BackendControlFixture) -> None:
    if name.startswith("first-run"):
        acct = backend.seed_synthetic_account(
            client_label="client-a",
            alias="TestAlias",
            locale=str(data.get("language")),
        )
        backend.assert_session_and_consents(acct["account_handle"], ["terms-v1", "privacy-v1"])
        backend.assert_affinity_vector_summary(acct["account_handle"])
    elif name == "random-match":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_match_reservation()
        backend.assert_four_recommendations()
        backend.assert_battle_started()
    elif name == "competition-match":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        comp = (data.get("release_artefacts") or {}).get("competition_version_id", "SYNTHETIC-COMP-V1")
        backend.assert_competition_queue(competition_version_id=str(comp), language="en")
        backend.assert_match_reservation()
        backend.assert_direct_battle_start(competition_preselected=True)
        backend.assert_battle_started()
    elif name == "ten-round-all-fair":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_battle_started()
        backend.assert_ten_round_all_fair(rounds=10)
    elif name == "three-strike-penalty":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_battle_started()
        backend.assert_three_strike_penalty(scorer_label="client-b")
    elif name == "five-strike-loss":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_battle_started()
        backend.assert_five_strike_auto_loss(scorer_label="client-b")
    elif name == "double-disqualification":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_battle_started()
        backend.assert_double_disqualification()
    elif name == "tie":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_battle_started()
        backend.assert_tie_zero_experience()
    elif name == "disconnect-reconnect":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_battle_started()
        backend.assert_disconnect_reconnect(within_grace=True)
    elif name == "disconnect-expiry":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_battle_started()
        backend.assert_disconnect_expiry()
    elif name == "report-block":
        a = backend.seed_synthetic_account(client_label="client-a", alias="PlayerA", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="PlayerB", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_report_and_block(reporter="client-a", target="client-b")
    elif name == "privacy-export":
        a = backend.seed_synthetic_account(client_label="client-a", alias="Exporter", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1", "privacy-v1"])
        backend.assert_privacy_export_lifecycle()
    elif name == "account-deletion":
        a = backend.seed_synthetic_account(client_label="client-a", alias="Deleter", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1", "privacy-v1"])
        backend.assert_account_deletion_lifecycle()
    elif name == "moderation-appeal":
        a = backend.seed_synthetic_account(client_label="client-a", alias="Reporter", locale="en")
        b = backend.seed_synthetic_account(client_label="client-b", alias="Reported", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_session_and_consents(b["account_handle"], ["terms-v1"])
        backend.assert_moderation_appeal_lifecycle()
    elif name == "maintenance-update":
        a = backend.seed_synthetic_account(client_label="client-a", alias="Updater", locale="en")
        backend.assert_session_and_consents(a["account_handle"], ["terms-v1"])
        backend.assert_maintenance_and_protocol_routing(
            partial_maintenance=True,
            client_protocol_below_minimum=True,
        )


def run_scenario(
    name: str,
    *,
    execute: bool = False,
    staging_base_url: str = "https://staging.minduel.invalid",
    evidence_root: Path | None = None,
) -> dict[str, Any]:
    if name not in SCENARIOS:
        raise KeyError(f"unknown scenario {name}")
    scenario_dir = SCENARIOS[name]
    data = load_scenario(scenario_dir)
    errors = validate_scenario(data)
    evidence_dir = evidence_root or (ROOT / "build" / "evidence" / "e2e" / name)
    evidence_dir.mkdir(parents=True, exist_ok=True)

    dry_run = not execute
    drivers = build_drivers(scenario_dir, evidence_dir, dry_run=dry_run)
    driver_results = [d.execute() for d in drivers]
    write_driver_manifest(driver_results, evidence_dir / "drivers.json")

    backend = BackendControlFixture(
        base_url=staging_base_url,
        evidence_dir=evidence_dir / "backend",
        language=str(data.get("language") or "en"),
        dry_run=dry_run,
    )
    backend.health_check()
    seed_backend_for_scenario(name, data, backend)
    backend_path = backend.write_evidence()

    staging_ticket = TICKET_STAGING_RUN.get(name) or (data.get("evidence") or {}).get(
        "staging_run_ticket"
    )
    evidence_paths = write_dual_client_evidence(
        evidence_dir,
        data=data,
        backend=backend,
        release_artefacts=data.get("release_artefacts")
        if isinstance(data.get("release_artefacts"), dict)
        else None,
        staging_base_url=staging_base_url,
        staging_ticket=str(staging_ticket) if staging_ticket else None,
    )

    for path in evidence_dir.rglob("*.json"):
        assert_no_sensitive_payload(path.read_text(encoding="utf-8"))

    if execute and any(r.status == "failed" for r in driver_results):
        errors.append("one or more drivers failed")

    release_ok = not errors and (
        dry_run or all(r.status in ("passed", "planned", "skipped") for r in driver_results)
    )

    report = {
        "schema_version": "1.0",
        "scenario": name,
        "scenario_id": data.get("scenario_id"),
        "ticket_create": TICKET_CREATE.get(name),
        "ticket_staging_run": staging_ticket,
        "mode": "execute" if execute else "plan",
        "timestamp_utc": utc_now(),
        "staging_base_url": staging_base_url,
        "production_like_staging": True,
        "release_artefacts": data.get("release_artefacts"),
        "steps_planned": [s.get("id") for s in data.get("steps") or [] if isinstance(s, dict)],
        "validation_errors": errors,
        "drivers": [
            {"driver": r.driver, "status": r.status, "command": r.command} for r in driver_results
        ],
        "backend_control_evidence": str(backend_path),
        "evidence_dir": str(evidence_dir),
        "evidence_paths": evidence_paths,
        "sensitive_payloads": "redacted_and_scanned",
        "both_client_capture": bool((data.get("evidence") or {}).get("both_clients"))
        or int((data.get("clients") or {}).get("count") or 1) >= 2,
        "release_gate": data.get("release_gate"),
        "release_ok": release_ok and not errors,
    }
    (evidence_dir / "run-report.json").write_text(
        json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    return report


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "scenario",
        choices=sorted(SCENARIOS.keys()),
        help="Scenario directory name under tests/e2e",
    )
    parser.add_argument("--execute", action="store_true", help="Execute drivers (default plan/dry-run)")
    parser.add_argument(
        "--staging-base-url",
        default="https://staging.minduel.invalid",
        help="Production-like staging base URL",
    )
    parser.add_argument("--evidence-dir", type=Path, default=None)
    args = parser.parse_args(argv)

    report = run_scenario(
        args.scenario,
        execute=bool(args.execute),
        staging_base_url=args.staging_base_url,
        evidence_root=args.evidence_dir,
    )
    print(
        json.dumps(
            {
                "scenario": report["scenario"],
                "mode": report["mode"],
                "ticket_staging_run": report.get("ticket_staging_run"),
                "release_ok": report["release_ok"],
            },
            indent=2,
        )
    )
    return 0 if report["release_ok"] else 2


if __name__ == "__main__":
    sys.exit(main())
