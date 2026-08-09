#!/usr/bin/env python3
"""Destructive local Redis restart/loss acceptance against the real Compose stack."""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import subprocess
import sys
import time

from local_stack import ROOT, compose_command, environment


EVIDENCE = ROOT / "build" / "evidence" / "phase-13" / "redis-restart-loss.json"
CONFIRMATION = "DISRUPT MINDUEL LOCAL REDIS"


def run(command: list[str], *, check: bool = True) -> subprocess.CompletedProcess[str]:
    return subprocess.run(command, cwd=ROOT, check=check, capture_output=True, text=True)


def compose(values: dict[str, str], *args: str, check: bool = True) -> subprocess.CompletedProcess[str]:
    return run(compose_command(values["MINDUEL_NETWORK_PROFILE"], *args), check=check)


def redis_cli(values: dict[str, str], *args: str, check: bool = True) -> subprocess.CompletedProcess[str]:
    return compose(
        values, "exec", "-T", "redis", "redis-cli", "--no-auth-warning",
        "-a", values["REDIS_PASSWORD"], *args, check=check,
    )


def durable_fingerprint(values: dict[str, str]) -> str:
    sql = """
      SELECT md5(coalesce(string_agg(concat_ws('|', id, battle_id, outcome,
        finalised_at, rule_version, account_a_raw, account_b_raw,
        account_a_strikes, account_b_strikes, account_a_penalty,
        account_b_penalty, account_a_adjusted, account_b_adjusted,
        coalesce(winner_account_id::text, 'NULL')), E'\\n' ORDER BY id), ''))
      FROM minduel.battle_result
    """
    completed = compose(
        values, "exec", "-T", "postgres", "psql", "--no-psqlrc",
        "--tuples-only", "--no-align", "--set", "ON_ERROR_STOP=1",
        "--username", values["POSTGRES_USER"], "--dbname", values["POSTGRES_DB"],
        "--command", sql,
    )
    return completed.stdout.strip()


def service_container(values: dict[str, str], service: str) -> str:
    container = compose(values, "ps", "--quiet", service).stdout.strip()
    if not container:
        raise RuntimeError(f"Compose service is not running: {service}")
    return container


def wait_healthy(values: dict[str, str], service: str, timeout_seconds: int = 90) -> None:
    container = service_container(values, service)
    deadline = time.monotonic() + timeout_seconds
    while time.monotonic() < deadline:
        status = run(
            ["docker", "inspect", "--format", "{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}", container],
            check=False,
        ).stdout.strip()
        if status in {"healthy", "running"}:
            return
        time.sleep(1)
    raise RuntimeError(f"{service} did not become healthy within {timeout_seconds} seconds")


def key_count(values: dict[str, str], pattern: str) -> int:
    output = redis_cli(values, "--scan", "--pattern", pattern).stdout
    return len([line for line in output.splitlines() if line.strip()])


def acceptance(confirm: str) -> Path:
    if confirm != CONFIRMATION:
        raise RuntimeError(f'exact confirmation required: --confirm "{CONFIRMATION}"')
    if os.environ.get("MINDUEL_LIVE_ACCEPTANCE") != "1":
        raise RuntimeError("MINDUEL_LIVE_ACCEPTANCE=1 is required for destructive local resilience tests")
    values = environment()
    wait_healthy(values, "postgres")
    wait_healthy(values, "redis")
    wait_healthy(values, "backend")

    before_fingerprint = durable_fingerprint(values)
    before_dbsize = int(redis_cli(values, "DBSIZE").stdout.strip())
    before_queue_keys = key_count(values, "queue:*") + key_count(values, "account-live-context:*")

    compose(values, "stop", "redis")
    stopped_ping = compose(
        values, "run", "--rm", "--no-deps", "redis", "redis-cli",
        "--no-auth-warning", "-h", "redis", "-a", values["REDIS_PASSWORD"], "PING",
        check=False,
    )
    if stopped_ping.returncode == 0:
        raise RuntimeError("Redis remained reachable after Compose stopped it")
    compose(values, "start", "redis")
    wait_healthy(values, "redis")
    if redis_cli(values, "PING").stdout.strip() != "PONG":
        raise RuntimeError("Redis did not answer PONG after restart")
    after_restart_fingerprint = durable_fingerprint(values)
    if after_restart_fingerprint != before_fingerprint:
        raise RuntimeError("durable battle results changed during Redis restart")

    redis_cli(values, "FLUSHDB")
    if int(redis_cli(values, "DBSIZE").stdout.strip()) != 0:
        raise RuntimeError("Redis loss simulation left ephemeral keys behind")
    compose(values, "restart", "backend")
    wait_healthy(values, "backend", 120)
    after_loss_fingerprint = durable_fingerprint(values)
    if after_loss_fingerprint != before_fingerprint:
        raise RuntimeError("durable battle results changed after total Redis loss")
    after_loss_queue_keys = key_count(values, "queue:*") + key_count(values, "account-live-context:*")
    if after_loss_queue_keys != 0:
        raise RuntimeError("backend restart recreated phantom queue/live-context memberships")

    payload = {
        "schemaVersion": "1.0",
        "outcome": "PASS",
        "redisRestarted": True,
        "redisLossSimulatedWithFlushDb": True,
        "backendRecoveredHealthy": True,
        "durableBattleResultFingerprintBefore": before_fingerprint,
        "durableBattleResultFingerprintAfterRestart": after_restart_fingerprint,
        "durableBattleResultFingerprintAfterLoss": after_loss_fingerprint,
        "redisKeysBefore": before_dbsize,
        "queueAndLiveContextKeysBefore": before_queue_keys,
        "queueAndLiveContextKeysAfterLoss": after_loss_queue_keys,
        "queueRecoveryPolicy": "fail-closed empty state; authenticated clients explicitly rejoin",
        "verifiedAt": datetime.now(timezone.utc).isoformat(),
    }
    EVIDENCE.parent.mkdir(parents=True, exist_ok=True)
    EVIDENCE.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
    return EVIDENCE


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--confirm", required=True)
    args = parser.parse_args(argv)
    print(acceptance(args.confirm))
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (RuntimeError, subprocess.CalledProcessError, KeyError) as error:
        print(f"Redis resilience acceptance failed: {error}", file=sys.stderr)
        raise SystemExit(1)
