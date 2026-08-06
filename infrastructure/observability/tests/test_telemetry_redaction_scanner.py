"""Ticket 2134: telemetry redaction scanner fails on forbidden log/trace/metric values."""

from __future__ import annotations

import json
import sys
from pathlib import Path

import pytest

TOOLS = Path(__file__).resolve().parents[1] / "tools"
if str(TOOLS) not in sys.path:
    sys.path.insert(0, str(TOOLS))

from telemetry_redaction_scanner import ScanResult  # noqa: E402
from telemetry_redaction_scanner import scan_payload as scan_payload_fn  # noqa: E402
from telemetry_redaction_scanner import scan_paths as scan_paths_fn  # noqa: E402

FIXTURES = Path(__file__).resolve().parent / "fixtures" / "telemetry"


@pytest.fixture(scope="module", autouse=True)
def _ensure_fixtures(tmp_path_factory) -> None:
    FIXTURES.mkdir(parents=True, exist_ok=True)
    clean = {
        "type": "log",
        "body": "request completed status=2xx method=GET uri=/api/v1/status",
        "attributes": {"environment": "staging", "release": "r1"},
    }
    dirty_log = {
        "type": "log",
        "body": "login failed access_token=supersecret.jwt.token",
        "attributes": {"environment": "staging"},
    }
    dirty_span = {
        "type": "span",
        "traceId": "abc",
        "spanId": "def",
        "attributes": {
            "http.method": "POST",
            "http.request.body": "{\"alias\":\"ShadowKnight\"}",
            "minduel.battle.state_conflict": "true",
        },
    }
    dirty_metric = {
        "type": "metric",
        "name": "http.server.requests",
        "datapoints": [
            {
                "labels": {
                    "method": "GET",
                    "uri": "/api/v1/status",
                    "status": "2xx",
                    "accountId": "550e8400-e29b-41d4-a716-446655440000",
                }
            }
        ],
    }
    clean_metric = {
        "type": "metric",
        "name": "http.server.requests",
        "datapoints": [
            {"labels": {"method": "GET", "uri": "/api/v1/status", "status": "2xx"}}
        ],
    }
    (FIXTURES / "clean.jsonl").write_text(
        json.dumps(clean) + "\n" + json.dumps(clean_metric) + "\n", encoding="utf-8"
    )
    (FIXTURES / "dirty.jsonl").write_text(
        "\n".join(json.dumps(x) for x in (dirty_log, dirty_span, dirty_metric)) + "\n",
        encoding="utf-8",
    )
    (FIXTURES / "e2e-bundle.json").write_text(
        json.dumps({"logs": [clean], "spans": [dirty_span], "metrics": [clean_metric]}),
        encoding="utf-8",
    )


def test_scanner_passes_clean_telemetry() -> None:
    result = scan_paths_fn([FIXTURES / "clean.jsonl"])
    assert result.ok, result.fail_message()


def test_scanner_fails_on_forbidden_log_token() -> None:
    result = ScanResult()
    scan_payload_fn(
        [
            {
                "type": "log",
                "body": "Authorization: Bearer abc.def.ghi",
                "attributes": {},
            }
        ],
        result,
    )
    assert not result.ok
    assert any("Bearer" in f.sample or "bearer" in f.reason.lower() or "token" in f.reason.lower() for f in result.findings)


def test_scanner_fails_on_request_body_and_account_label() -> None:
    result = scan_paths_fn([FIXTURES / "dirty.jsonl"])
    assert not result.ok
    channels = {f.channel for f in result.findings}
    assert "log" in channels or "trace" in channels or "metric" in channels
    blob = result.fail_message().lower()
    assert "account" in blob or "body" in blob or "token" in blob or "alias" in blob


def test_scanner_fails_e2e_bundle_with_restricted_span_body() -> None:
    result = scan_paths_fn([FIXTURES / "e2e-bundle.json"])
    assert not result.ok
    assert any("body" in f.reason.lower() or "alias" in f.sample.lower() for f in result.findings)


def test_scanner_flags_report_note_and_vector() -> None:
    result = ScanResult()
    scan_payload_fn(
        [
            {
                "type": "log",
                "body": "moderator viewed report_note=harassment details here",
                "attributes": {"affinity_vector": "[0.1,0.2]"},
            }
        ],
        result,
    )
    assert not result.ok
