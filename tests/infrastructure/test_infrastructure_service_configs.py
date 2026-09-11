from pathlib import Path
import re

import yaml


ROOT = Path(__file__).resolve().parents[2]
INFRASTRUCTURE = ROOT / "infrastructure"


def test_redis_is_authenticated_bounded_private_and_ephemeral() -> None:
    config = (INFRASTRUCTURE / "redis" / "redis.conf").read_text(encoding="utf-8")
    assert re.search(r"(?m)^requirepass\s+\S+", config)
    assert re.search(r"(?m)^maxmemory\s+\d+(mb|gb)$", config)
    assert "maxmemory-policy volatile-lru" in config
    assert "maxclients 10000" in config
    assert "lua-time-limit 50" in config
    assert "protected-mode yes" in config
    assert "bind 0.0.0.0" not in config
    assert "appendonly no" in config
    assert 'save ""' in config


def test_livekit_is_two_party_audio_only_without_recording() -> None:
    config = yaml.safe_load(
        (INFRASTRUCTURE / "livekit" / "livekit.local.yaml").read_text(encoding="utf-8")
    )
    assert config["room"]["max_participants"] == 2
    assert config["room"]["auto_create"] is False
    assert config["room"]["enabled_codecs"] == [{"mime": "audio/opus"}]
    assert "egress" not in config
    assert "recording" not in config
    assert all(key.startswith("synthetic-local-") for key in config["keys"])


def test_coturn_requires_credentials_and_has_udp_tls_loopback_guards() -> None:
    config = (INFRASTRUCTURE / "coturn" / "turnserver.local.conf").read_text(encoding="utf-8")
    for directive in (
        "listening-port=3478",
        "tls-listening-port=5349",
        "lt-cred-mech",
        "fingerprint",
        "denied-peer-ip=127.0.0.0-127.255.255.255",
        "denied-peer-ip=::1",
        "no-multicast-peers",
    ):
        assert directive in config
    assert not re.search(r"(?m)^allow-loopback-peers(?:=|$)", config)
    assert not re.search(r"(?m)^cli(?:=|$)", config)
    assert not re.search(r"(?m)^user=[^:]+:.+$", config)
    compose = yaml.safe_load(
        (INFRASTRUCTURE / "compose" / "compose.yaml").read_text(encoding="utf-8")
    )
    command = compose["services"]["coturn"]["command"]
    assert any(value.startswith("--user=${TURN_USERNAME:") for value in command)
    assert re.search(r"(?m)^cert=.+$", config)
    assert re.search(r"(?m)^pkey=.+$", config)


def test_otel_redacts_sensitive_attributes_in_every_signal_pipeline() -> None:
    config = yaml.safe_load(
        (INFRASTRUCTURE / "otel" / "otel-collector.yaml").read_text(encoding="utf-8")
    )
    redaction = config["processors"]["transform/redact"]
    assert redaction["trace_statements"]
    assert redaction["metric_statements"]
    assert redaction["log_statements"]
    for pipeline in ("traces", "metrics", "logs"):
        assert "transform/redact" in config["service"]["pipelines"][pipeline]["processors"]
    restricted = config["processors"]["attributes/drop_restricted"]["actions"]
    restricted_keys = {action["key"] for action in restricted}
    assert {
        "access_token", "refresh_token", "minduel.affinity_vector", "assessment_answer",
        "report_note", "e2ee_key", "private_profile", "profile_alias",
    } <= restricted_keys


def test_otel_routes_container_logs_and_collects_local_resource_metrics() -> None:
    config = yaml.safe_load(
        (INFRASTRUCTURE / "otel" / "otel-collector.yaml").read_text(encoding="utf-8")
    )
    pipelines = config["service"]["pipelines"]
    assert "filelog/containers" in pipelines["logs"]["receivers"]
    assert "otlphttp/loki" in pipelines["logs"]["exporters"]
    assert {"docker_stats", "postgresql", "redis", "spanmetrics"} <= set(
        pipelines["metrics"]["receivers"]
    )
    assert "spanmetrics" in pipelines["traces"]["exporters"]


def test_prometheus_contains_only_expected_local_scrape_targets() -> None:
    config = yaml.safe_load(
        (INFRASTRUCTURE / "prometheus" / "prometheus.yml").read_text(encoding="utf-8")
    )
    targets = {
        target
        for job in config["scrape_configs"]
        for group in job["static_configs"]
        for target in group["targets"]
    }
    assert targets == {
        "prometheus:9090", "otel-collector:8889", "backend:9000", "livekit:6789"
    }


def test_http_boundaries_emit_json_logs_and_forward_the_same_correlation_id() -> None:
    for path in (
        INFRASTRUCTURE / "reverse-proxy" / "nginx.conf",
        ROOT / "admin-web" / "container" / "nginx.conf",
    ):
        config = path.read_text(encoding="utf-8")
        assert "log_format minduel_json escape=json" in config
        assert '"correlationId":"$request_id"' in config
        assert "proxy_set_header X-Correlation-Id $request_id;" in config


def test_postgres_and_redis_are_immutable_digest_pinned() -> None:
    compose = yaml.safe_load(
        (INFRASTRUCTURE / "compose" / "compose.yaml").read_text(encoding="utf-8")
    )
    lock = yaml.safe_load((ROOT / "config" / "container-digests.lock").read_text(encoding="utf-8"))
    for service in ("postgres", "redis"):
        image = compose["services"][service]["image"]
        assert re.fullmatch(r"[^@]+@sha256:[0-9a-f]{64}", image)
    assert lock["images"]["postgresql_base"]["version"] == "18.4"
    assert lock["images"]["redis"]["version"] == "8.8"
    assert compose["services"]["postgres"]["image"].endswith(
        lock["images"]["postgresql_pgvector_runtime"]["digest"]
    )
    assert compose["services"]["redis"]["image"].endswith(lock["images"]["redis"]["digest"])
