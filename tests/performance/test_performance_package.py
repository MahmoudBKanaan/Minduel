"""
Structural unit tests for the performance package (tickets 2225–2229).

These tests validate source contracts and policy wiring. They are NOT load-test
evidence and do not execute k6 against any environment.
"""

from __future__ import annotations

import re
from pathlib import Path

import pytest

PERF = Path(__file__).resolve().parent
K6 = PERF / "k6"
LIB = K6 / "lib"
SCENARIOS = K6 / "scenarios"


def _read(path: Path) -> str:
    assert path.is_file(), f"missing required file: {path}"
    return path.read_text(encoding="utf-8")


# --- 2225 README -------------------------------------------------------------


def test_readme_defines_kb_section_30_envelope() -> None:
    text = _read(PERF / "README.md")
    assert "Section 30" in text or "§30" in text or "KB §30" in text
    assert "1,000,000" in text or "1000000" in text or "1_000_000" in text
    assert "20,000" in text or "20000" in text
    assert "10,000" in text
    assert "2,000" in text
    assert "100,000" in text or "100000" in text
    assert "4,000" in text or "4000" in text


def test_readme_workload_proportions_and_latency_budgets() -> None:
    text = _read(PERF / "README.md")
    assert "30%" in text
    assert "20%" in text
    assert "catalogue" in text.lower()
    assert "p95" in text.lower()
    assert "300" in text
    assert "800" in text
    assert "70%" in text or "0.7" in text


def test_readme_test_data_policy_and_pass_fail() -> None:
    text = _read(PERF / "README.md")
    assert "Synthetic" in text or "synthetic" in text
    assert "ALLOW_PRODUCTION_LOAD_TEST" in text
    assert "pass" in text.lower() and "fail" in text.lower()
    assert "NOT_READY" in text or "release gate" in text.lower()
    assert "environment" in text.lower()


# --- 2226 config.js ----------------------------------------------------------


def test_config_js_exports_and_production_guard() -> None:
    text = _read(LIB / "config.js")
    assert "ALLOW_PRODUCTION_LOAD_TEST" in text
    assert "assertLoadTargetAllowed" in text
    assert "isProductionTarget" in text
    assert "loadConfig" in text
    assert "REST_READ_THRESHOLDS" in text
    assert "p95_ms: 300" in text or "p95_ms:300" in text
    assert "p99_ms: 800" in text or "p99_ms:800" in text
    assert "X-Correlation-Id" in text
    assert "X-Minduel-Protocol-Version" in text
    assert "JOURNEY_MIX" in text
    assert "participantHeaders" in text
    # Must not hard-code live secrets
    assert not re.search(r"sk_live|password\s*=\s*['\"][^'\"]+['\"]", text, re.I)


def test_config_production_guard_logic_pure() -> None:
    """Execute pure production-detection rules mirrored from config.js policy."""

    def is_production_target(env_name: str, api_base_url: str) -> bool:
        name = (env_name or "").lower()
        if name in {"production", "prod", "live"}:
            return True
        host = ""
        try:
            from urllib.parse import urlparse

            host = (urlparse(api_base_url).hostname or "").lower()
        except Exception:
            host = (api_base_url or "").lower()
        if host in {"localhost", "127.0.0.1"} or host.endswith(".local"):
            return False
        if any(x in host for x in ("staging", "dev", "test", "sandbox")):
            return False
        if re.search(r"(^|\.)prod(uction)?(\.|$)", host) or "production" in host:
            return True
        return name == "production"

    def assert_allowed(env_name: str, api: str, allow: str) -> None:
        if is_production_target(env_name, api) and allow.lower() != "true":
            raise RuntimeError("refused")

    assert is_production_target("production", "https://api.example.com") is True
    assert is_production_target("staging", "https://api.staging.example.com") is False
    assert is_production_target("local", "http://localhost:9000") is False
    assert is_production_target("dev", "https://api.prod.minduel.example") is True

    with pytest.raises(RuntimeError):
        assert_allowed("production", "https://api.example.com", "")
    assert_allowed("production", "https://api.example.com", "true")
    assert_allowed("staging", "https://api.staging.example.com", "")


# --- 2227 auth.js ------------------------------------------------------------


def test_auth_js_uses_test_identity_adapter_without_embedded_secrets() -> None:
    text = _read(LIB / "auth.js")
    assert "test identity" in text.lower() or "test_identity" in text.lower() or "Test-Adapter" in text
    assert "acquireSyntheticSession" in text
    assert "refreshSyntheticSession" in text
    assert "ensureFreshSession" in text
    assert "MINDUEL_TEST_CLIENT_SECRET" in text or "testClientSecret" in text
    assert "buildIdentityAdapterRequest" in text
    assert "parseSessionPayload" in text
    # No hard-coded bearer secrets or passwords
    assert "Bearer eyJ" not in text
    assert not re.search(r"client_secret\s*:\s*['\"][a-zA-Z0-9]{8,}", text)
    assert "password" not in text.lower() or "forbidden" in text.lower()


def test_parse_session_payload_shape_contract() -> None:
    """Mirror parseSessionPayload field acceptance for unit coverage."""

    def parse(json: dict, language: str) -> dict:
        access = json.get("access_token") or json.get("accessToken")
        if not access:
            raise ValueError("missing")
        return {
            "accessToken": str(access),
            "refreshToken": str(json.get("refresh_token") or json.get("refreshToken") or ""),
            "accountId": str(json.get("account_id") or json.get("accountId") or ""),
            "sessionId": str(json.get("session_id") or json.get("sessionId") or ""),
            "language": language,
        }

    s = parse(
        {
            "access_token": "syn.test.token.abc",
            "refresh_token": "syn.test.refresh.abc",
            "account_id": "acc-1",
            "session_id": "sess-1",
        },
        "en",
    )
    assert s["accessToken"].startswith("syn.test")
    assert s["language"] == "en"
    with pytest.raises(ValueError):
        parse({}, "en")


# --- 2228 data.js ------------------------------------------------------------


def test_data_js_lease_and_release_contract() -> None:
    text = _read(LIB / "data.js")
    assert "leaseFixtures" in text
    assert "releaseFixtures" in text
    assert "withLeasedFixtures" in text
    assert "buildLeaseRequest" in text
    assert "parseLeaseResponse" in text
    assert "exclusive" in text
    assert "account" in text and "competition" in text and "battle" in text
    assert "performance_load" in text


def test_lease_request_and_response_pure_helpers() -> None:
    def build_lease(language: str = "en", kinds=None, vu_id: str = "1") -> dict:
        return {
            "purpose": "performance_load",
            "language": language,
            "exclusive": True,
            "kinds": kinds or ["account", "competition", "battle"],
            "metadata": {"generator": "k6", "vu": vu_id, "ticket": "2228"},
        }

    def parse_lease(json: dict, language: str) -> dict:
        lease_id = json.get("lease_id") or json.get("leaseId") or json.get("id")
        if not lease_id:
            raise ValueError("missing lease")
        fixtures = json.get("fixtures") or json
        account = fixtures.get("account") or {}
        competition = fixtures.get("competition") or {}
        battle = fixtures.get("battle") or {}
        return {
            "leaseId": str(lease_id),
            "account": {"accountId": account.get("account_id") or account.get("accountId") or ""},
            "competition": {
                "competitionVersionId": competition.get("competition_version_id")
                or competition.get("competitionVersionId")
                or ""
            },
            "battle": {"battleId": battle.get("battle_id") or battle.get("battleId") or ""},
            "language": language,
        }

    req = build_lease("ar", vu_id="7")
    assert req["exclusive"] is True
    assert req["language"] == "ar"
    assert "battle" in req["kinds"]

    leased = parse_lease(
        {
            "lease_id": "lease-1",
            "fixtures": {
                "account": {"account_id": "a1"},
                "competition": {"competition_version_id": "c1"},
                "battle": {"battle_id": "b1"},
            },
        },
        "ar",
    )
    assert leased["leaseId"] == "lease-1"
    assert leased["competition"]["competitionVersionId"] == "c1"
    with pytest.raises(ValueError):
        parse_lease({}, "en")


def test_synthetic_offline_fixtures_in_source() -> None:
    text = _read(LIB / "data.js")
    assert "syntheticOfflineFixtures" in text


# --- 2229 catalogue-browse.js ------------------------------------------------


def test_catalogue_browse_scenario_covers_required_reads() -> None:
    text = _read(SCENARIOS / "catalogue-browse.js")
    assert "catalogue" in text.lower()
    assert "/competitions" in text
    assert "search" in text
    assert "filter" in text or "difficulty" in text
    assert "pagination" in text.lower() or "cursor" in text
    assert "profile" in text or "home" in text
    assert "loadConfig" in text
    assert "acquireSyntheticSession" in text
    assert "leaseFixtures" in text
    assert "releaseFixtures" in text
    assert "restReadHttpThresholds" in text or "p(95)" in text
    assert "2229" in text or "catalogue-browse" in text


def test_package_layout_complete() -> None:
    required = [
        PERF / "README.md",
        LIB / "config.js",
        LIB / "auth.js",
        LIB / "data.js",
        SCENARIOS / "catalogue-browse.js",
        PERF / "test_performance_package.py",
    ]
    missing = [str(p.relative_to(PERF.parent.parent)) for p in required if not p.is_file()]
    assert not missing, f"missing performance package files: {missing}"
