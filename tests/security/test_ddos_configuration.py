from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]


def load(name: str) -> dict:
    return yaml.safe_load((ROOT / "config" / "ddos" / name).read_text(encoding="utf-8"))


def test_dns_edge_configuration_is_fail_closed_and_matches_terraform_controls() -> None:
    config = load("dns-edge.yaml")
    armor = config["edge"]["cloud-armor"]
    tls = config["edge"]["tls"]

    assert config["dns"]["managed"] is True
    assert config["dns"]["dnssec"] == "required"
    assert config["edge"]["public-ports"] == [443]
    assert tls == {
        "termination": "managed-certificate",
        "minimum-version": "TLS_1_2",
        "profile": "RESTRICTED",
    }
    assert armor["adaptive-protection"] == "unavailable-on-regional-policy"
    assert armor["preview-in-production"] is False
    assert armor["ip-rate-limit"]["requests"] < armor["ip-rate-limit"]["ban-threshold"]
    assert config["edge"]["origin"]["public-address-forbidden"] is True

    terraform = (ROOT / "infrastructure/terraform/modules/edge/main.tf").read_text(encoding="utf-8")
    for required in (
        "google_dns_managed_zone",
        'state = "on"',
        "google_compute_region_ssl_policy",
        'min_tls_version = "TLS_1_2"',
        'profile         = "RESTRICTED"',
        "rate_based_ban",
        "google_compute_region_target_https_proxy",
    ):
        assert required in terraform
    assert "adaptive_protection_config" not in terraform


def test_http_configuration_has_allow_lists_bounded_limits_quotas_and_recovery() -> None:
    config = load("http.yaml")
    admission = config["admission"]
    limits = config["limits"]
    quotas = config["quotas"]

    assert "TRACE" not in admission["methods"]
    assert admission["public-path-prefixes"] == ["/v1/"]
    assert admission["content-types"]["state-changing"] == [
        "application/json",
        "application/json;charset=utf-8",
    ]
    assert limits["request-body-bytes"] == 65536
    assert limits["request-header-bytes"] == 8192
    assert limits["request-header-count"] == 50
    assert limits["require-content-length-for-body"] is True
    assert 0 < limits["request-timeout-milliseconds"] <= 30000
    assert limits["maximum-bounded-quota-keys"] == 100000
    assert set(quotas) >= {"ip", "authenticated-account", "suspected-bot", "response"}
    assert quotas["response"]["status"] == 429
    assert quotas["response"]["disclose-remaining-quota"] is False


def test_controlled_abuse_test_covers_rejection_bounds_integrity_and_recovery() -> None:
    test_source = (
        ROOT
        / "backend/application/src/test/java/com/minduel/config/HttpDdosAdmissionAbuseTest.java"
    ).read_text(encoding="utf-8")
    for evidence in (
        "Too Many Requests",
        "retainedQuotaKeys",
        "must not mutate durable state",
        "advanceSeconds",
        "WINDOW_SECONDS",
    ):
        assert evidence in test_source
