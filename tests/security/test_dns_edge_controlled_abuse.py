from pathlib import Path

import yaml

from tools.security.ddos_edge_abuse import EdgeAbuseModel


ROOT = Path(__file__).resolve().parents[2]


def test_controlled_edge_abuse_rejects_safely_preserves_integrity_and_recovers() -> None:
    config = yaml.safe_load(
        (ROOT / "config/ddos/dns-edge.yaml").read_text(encoding="utf-8")
    )
    policy = config["edge"]["cloud-armor"]["ip-rate-limit"]
    model = EdgeAbuseModel(
        rate_limit=policy["requests"],
        ban_threshold=policy["ban-threshold"],
        interval_seconds=policy["interval-seconds"],
        ban_duration_seconds=policy["ban-duration-seconds"],
        maximum_keys=32,
    )
    durable_operations: list[str] = []

    for attempt in range(policy["requests"]):
        if model.admit("203.0.113.50", now_seconds=0):
            durable_operations.append(f"accepted-{attempt}")

    assert model.admit("203.0.113.50", now_seconds=0) is False
    assert len(durable_operations) == policy["requests"]
    assert model.retained_keys == 1

    # A cardinality flood cannot grow accounting state without bound.
    for attacker in range(100):
        model.admit(f"198.51.100.{attacker}", now_seconds=1)
    assert model.retained_keys <= 32
    assert len(durable_operations) == policy["requests"]

    recovery_time = max(
        config["recovery"]["quiet-period-seconds"],
        policy["interval-seconds"] + 1,
    )
    assert model.admit("203.0.113.50", now_seconds=recovery_time) is True


def test_attack_ban_stops_work_until_ban_expires() -> None:
    model = EdgeAbuseModel(
        rate_limit=2,
        ban_threshold=3,
        interval_seconds=60,
        ban_duration_seconds=120,
    )
    assert model.admit("192.0.2.4", 0) is True
    assert model.admit("192.0.2.4", 0) is True
    assert model.admit("192.0.2.4", 0) is False
    assert model.admit("192.0.2.4", 0) is False
    assert model.admit("192.0.2.4", 60) is False
    assert model.admit("192.0.2.4", 121) is True

