#!/usr/bin/env python3
"""Run the multi-hour, synthetic-only local endurance gate for checklist 324."""
from __future__ import annotations

import argparse
import json
import os
import statistics
import subprocess
import sys
import time
import uuid
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from pathlib import Path

import yaml

import local_stack
from e2e_failure_evidence import collect_failure_bundle


ROOT = Path(__file__).resolve().parents[1]
CONFIG = ROOT / "config" / "local-soak.yaml"
CONFIRMATION = "RUN MINDUEL MULTI HOUR SOAK"
sys.path.insert(0, str(ROOT))
from tests.local.live_support import participant_token, request_json  # noqa: E402
from tests.local.test_live_websocket_contract import RawWebSocket, _ack  # noqa: E402


def parse_bytes(value: str) -> int:
    raw = value.strip().replace(" ", "")
    units = {
        "B": 1, "KB": 1_000, "MB": 1_000_000, "GB": 1_000_000_000,
        "KIB": 1024, "MIB": 1024**2, "GIB": 1024**3,
    }
    for unit in sorted(units, key=len, reverse=True):
        if raw.upper().endswith(unit):
            return int(float(raw[:-len(unit)]) * units[unit])
    return int(float(raw))


def memory_snapshot(profile: str) -> dict[str, int]:
    identifiers = local_stack.compose_result(profile, "ps", "-q")
    if identifiers.returncode or not identifiers.stdout.strip():
        raise RuntimeError("cannot resolve local Compose containers for memory sampling")
    ids = [line.strip() for line in identifiers.stdout.splitlines() if line.strip()]
    result = subprocess.run(
        ["docker", "stats", "--no-stream", "--format", "{{json .}}", *ids],
        cwd=ROOT, text=True, capture_output=True, check=False, timeout=30,
    )
    if result.returncode:
        raise RuntimeError("docker stats failed: " + result.stderr[-500:])
    memory = {}
    for line in result.stdout.splitlines():
        item = json.loads(line)
        usage = str(item["MemUsage"]).split("/", 1)[0]
        name = str(item.get("Name") or item.get("Container"))
        service = name.removeprefix("minduel-local-").rsplit("-", 1)[0]
        memory[service] = parse_bytes(usage)
    return memory


def redis_keys(profile: str, password: str, pattern: str) -> list[str]:
    result = local_stack.compose_result(
        profile, "exec", "-T", "redis", "redis-cli", "-a", password,
        "--no-auth-warning", "--scan", "--pattern", pattern,
    )
    if result.returncode:
        raise RuntimeError(f"Redis scan failed for {pattern}")
    return [line.strip() for line in result.stdout.splitlines() if line.strip()]


def redis_integer(profile: str, password: str, operation: str, key: str) -> int:
    result = local_stack.compose_result(
        profile, "exec", "-T", "redis", "redis-cli", "-a", password,
        "--no-auth-warning", operation, key,
    )
    if result.returncode:
        raise RuntimeError(f"Redis {operation} failed")
    return int(result.stdout.strip())


def coordination_snapshot(profile: str, values: dict[str, str]) -> dict[str, object]:
    password = values["REDIS_PASSWORD"]
    presence = sorted(set(redis_keys(profile, password, "presence:*") + redis_keys(profile, password, "minduel:presence:*")))
    sessions = redis_keys(profile, password, "minduel:ws:session:*")
    replay = redis_keys(profile, password, "minduel:ws:replay:*")
    replay_lengths = [redis_integer(profile, password, "LLEN", key) for key in replay]
    presence_ttls = [redis_integer(profile, password, "TTL", key) for key in presence]
    expired = local_stack.diagnostic_scalar(
        profile, values,
        "SELECT count(*) FROM minduel.match_reservation "
        "WHERE state IN ('RESERVED','ACCEPTED') AND expires_at <= CURRENT_TIMESTAMP",
    )
    return {
        "presenceKeys": len(presence),
        "unboundedPresenceKeys": sum(ttl == -1 for ttl in presence_ttls),
        "expiredPresenceKeysObserved": sum(ttl == -2 for ttl in presence_ttls),
        "websocketSessionKeys": len(sessions),
        "replayBufferKeys": len(replay),
        "replayEvents": sum(replay_lengths),
        "maximumReplayEventsPerRecipient": max(replay_lengths, default=0),
        "expiredActiveReservations": int(expired or -1),
        "liveKitRooms": local_stack.livekit_room_count(values),
    }


def stack_health(profile: str) -> dict[str, str]:
    result = local_stack.compose_result(profile, "ps", "--format", "json")
    records = local_stack.parse_compose_records(result.stdout) if result.returncode == 0 else []
    return {
        str(record.get("Service")): f"{record.get('State')}/{record.get('Health')}"
        for record in records
    }


def websocket_churn(tokens: list[str], count: int) -> list[bool]:
    def one(index: int) -> bool:
        client = RawWebSocket(tokens[index % len(tokens)])
        try:
            if client.status != 101:
                return False
            client.send_text(_ack(0))
            opcode, payload = client.receive()
            return opcode == 1 and b'"outcome":"ACKNOWLEDGED"' in payload
        finally:
            client.close()
    with ThreadPoolExecutor(max_workers=count) as pool:
        return list(pool.map(one, range(count)))


def rest_churn(token: str, count: int) -> list[bool]:
    headers = {"Authorization": f"Bearer {token}"}
    def one(_: int) -> bool:
        status, _, _ = request_json(
            "GET", "https://api.minduel.local/v1/competitions?language=en&limit=20", headers=headers
        )
        return status == 200
    with ThreadPoolExecutor(max_workers=min(count, 8)) as pool:
        return list(pool.map(one, range(count)))


def queue_churn(tokens: list[str]) -> list[int]:
    body = {
        "language": "en", "protocolVersion": "1.0", "contentBoundaries": [],
        "microphoneReady": True, "networkClass": "HIGH",
    }
    def join(token: str) -> int:
        status, _, _ = request_json(
            "POST", "https://api.minduel.local/v1/queues/random",
            headers={"Authorization": f"Bearer {token}", "Idempotency-Key": f"soak-join-{uuid.uuid4()}"},
            body=body,
        )
        return status
    with ThreadPoolExecutor(max_workers=len(tokens)) as pool:
        statuses = list(pool.map(join, tokens))
    time.sleep(1)
    for token in tokens:
        status, _, _ = request_json(
            "DELETE", "https://api.minduel.local/v1/queues/current",
            headers={"Authorization": f"Bearer {token}", "Idempotency-Key": f"soak-cancel-{uuid.uuid4()}"},
        )
        statuses.append(status)
    return statuses


def median_window(samples: list[dict[str, object]], service: str, first: bool) -> float:
    window = samples[: min(10, len(samples))] if first else samples[-min(10, len(samples)):]
    values = [int(sample["memoryBytes"].get(service, 0)) for sample in window]
    return statistics.median(values) if values else 0.0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--confirm", help=f"must be exactly {CONFIRMATION!r} for an acceptance run")
    parser.add_argument("--duration-hours", type=float)
    parser.add_argument("--evidence-dir", type=Path)
    parser.add_argument("--smoke", action="store_true", help="two short samples; never Phase 13 eligible")
    args = parser.parse_args(argv)
    config = yaml.safe_load(CONFIG.read_text(encoding="utf-8"))
    if not args.smoke and args.confirm != CONFIRMATION:
        parser.error("multi-hour confirmation did not match")
    duration_hours = args.duration_hours if args.duration_hours is not None else float(config["durationHours"])
    minimum = float(config["minimumAcceptanceHours"])
    if not args.smoke and duration_hours < minimum:
        parser.error(f"acceptance soak must be at least {minimum:g} hours")
    interval = 2 if args.smoke else int(config["sampleIntervalSeconds"])
    duration_seconds = 5 if args.smoke else duration_hours * 3600
    settle = 2 if args.smoke else int(config["cleanupSettleSeconds"])

    values = local_stack.environment()
    profile = values["MINDUEL_NETWORK_PROFILE"]
    status = local_stack.local_status(values)
    if status["healthyContainers"] != status["expectedContainers"] or status["backendReadiness"] != "UP":
        raise RuntimeError("the complete local stack must be healthy before soak")
    os.environ["MINDUEL_LIVE_ACCEPTANCE"] = "1"
    queue_tokens = [participant_token("local-participant-1"), participant_token("local-participant-2")]
    rest_token = queue_tokens[0]
    websocket_tokens = [participant_token("soak-websocket-1"), participant_token("soak-websocket-2")]

    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (args.evidence_dir or ROOT / "build/evidence/local-soak" / stamp).resolve()
    evidence.mkdir(parents=True, exist_ok=False)
    samples: list[dict[str, object]] = []
    requests_total = requests_failed = 0
    started_wall = datetime.now(timezone.utc)
    started = time.monotonic()
    baseline = coordination_snapshot(profile, values)
    sample_file = evidence / "samples.jsonl"
    index = 0
    while time.monotonic() - started < duration_seconds:
        sample_started = time.monotonic()
        rest = rest_churn(rest_token, int(config["restRequestsPerSample"]))
        sockets = websocket_churn(websocket_tokens, int(config["websocketConnectionsPerSample"]))
        requests_total += len(rest) + len(sockets)
        requests_failed += sum(not item for item in rest + sockets)
        queue_statuses = []
        if index % int(config["queueChurnEverySamples"]) == 0:
            queue_statuses = queue_churn(queue_tokens)
        sample = {
            "index": index,
            "capturedAt": datetime.now(timezone.utc).isoformat(),
            "elapsedSeconds": round(time.monotonic() - started, 3),
            "memoryBytes": memory_snapshot(profile),
            "coordination": coordination_snapshot(profile, values),
            "containerHealth": stack_health(profile),
            "restPassed": sum(rest), "restTotal": len(rest),
            "websocketPassed": sum(sockets), "websocketTotal": len(sockets),
            "queueStatuses": queue_statuses,
        }
        samples.append(sample)
        with sample_file.open("a", encoding="utf-8") as stream:
            stream.write(json.dumps(sample, sort_keys=True) + "\n")
        index += 1
        remaining = interval - (time.monotonic() - sample_started)
        if remaining > 0:
            time.sleep(remaining)

    time.sleep(settle)
    final = coordination_snapshot(profile, values)
    elapsed = time.monotonic() - started
    threshold = config["thresholds"]
    services = sorted({name for sample in samples for name in sample["memoryBytes"]})
    growth = {
        service: median_window(samples, service, False) - median_window(samples, service, True)
        for service in services
    }
    failures = []
    if not samples:
        failures.append("no samples")
    if requests_failed / max(1, requests_total) > float(threshold["maximumRequestErrorRate"]):
        failures.append("request error rate exceeded")
    if growth.get("backend", 0) > int(threshold["backendMemoryGrowthMiB"]) * 1024**2:
        failures.append("backend memory growth exceeded")
    if sum(growth.values()) > int(threshold["totalContainerMemoryGrowthMiB"]) * 1024**2:
        failures.append("total container memory growth exceeded")
    if any(sample["coordination"]["expiredActiveReservations"] > int(threshold["maximumExpiredActiveReservations"]) for sample in samples):
        failures.append("expired reservation remained active")
    if any(sample["coordination"]["unboundedPresenceKeys"] > int(threshold["maximumUnboundedPresenceKeys"]) for sample in samples):
        failures.append("presence key lacked TTL")
    if any(sample["coordination"]["maximumReplayEventsPerRecipient"] > int(threshold["maximumReplayEventsPerRecipient"]) for sample in samples):
        failures.append("replay buffer exceeded bound")
    if final["replayEvents"] - baseline["replayEvents"] > int(threshold["maximumReplayEventGrowth"]):
        failures.append("event buffer continued growing after churn")
    if final["presenceKeys"] > baseline["presenceKeys"]:
        failures.append("presence keys did not return to baseline")
    if final["websocketSessionKeys"] > baseline["websocketSessionKeys"]:
        failures.append("WebSocket session keys did not return to baseline")
    if final["liveKitRooms"] is None or baseline["liveKitRooms"] is None or final["liveKitRooms"] > baseline["liveKitRooms"]:
        failures.append("LiveKit rooms did not return to baseline")
    unhealthy = [sample["index"] for sample in samples if any(not value.startswith("running/healthy") for value in sample["containerHealth"].values())]
    if unhealthy:
        failures.append("container became unhealthy")
    eligible = not args.smoke and elapsed >= minimum * 3600
    if not eligible:
        failures.append("duration is not Phase 13 eligible")
    report = {
        "schemaVersion": "1.0", "checklist": 324,
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "startedAt": started_wall.isoformat(), "elapsedSeconds": round(elapsed, 3),
        "acceptanceEligible": eligible, "smoke": args.smoke,
        "sampleCount": len(samples), "baseline": baseline, "final": final,
        "requestErrorRate": requests_failed / max(1, requests_total),
        "memoryGrowthBytesByService": growth,
        "unhealthySampleIndexes": unhealthy,
        "failures": failures, "result": "PASS" if not failures else "FAIL",
        "audioCaptured": False,
    }
    (evidence / "manifest.json").write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    if failures:
        collect_failure_bundle(evidence, "local-soak")
    print(json.dumps(report, indent=2))
    return 0 if not failures else 1


if __name__ == "__main__":
    raise SystemExit(main())
