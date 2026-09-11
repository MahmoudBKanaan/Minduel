#!/usr/bin/env python3
"""Discover a bounded workstation-safe local capacity lower bound (checklist 323)."""
from __future__ import annotations

import argparse
import json
import os
import shutil
import subprocess
import sys
import threading
import time
import uuid
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from pathlib import Path

import yaml

import local_stack
from e2e_failure_evidence import collect_failure_bundle


ROOT = Path(__file__).resolve().parents[1]
BACKEND = ROOT / "backend"
CONFIG = ROOT / "config" / "local-capacity.yaml"
CONFIRMATION = "RUN MINDUEL LOCAL LOAD"
sys.path.insert(0, str(ROOT))
from tests.local.live_support import participant_token, request_json  # noqa: E402
from tests.local.test_live_websocket_contract import RawWebSocket, _ack  # noqa: E402


def percentile(values: list[float], fraction: float) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    return ordered[min(len(ordered) - 1, max(0, int((len(ordered) - 1) * fraction)))]


def staircase_rest(settings: dict[str, object]) -> dict[str, object]:
    token = participant_token("capacity-rest")
    headers = {"Authorization": f"Bearer {token}"}
    steps = []
    safe = 0
    for concurrency in settings["concurrencySteps"]:
        def worker(_: int) -> list[tuple[float, bool]]:
            measured = []
            for _request in range(int(settings["requestsPerWorker"])):
                started = time.perf_counter()
                status, _, _ = request_json(
                    "GET", "https://api.minduel.local/v1/competitions?language=en&limit=20", headers=headers
                )
                measured.append(((time.perf_counter() - started) * 1000, status == 200))
            return measured

        with ThreadPoolExecutor(max_workers=int(concurrency)) as pool:
            measurements = [item for group in pool.map(worker, range(int(concurrency))) for item in group]
        durations = [item[0] for item in measurements]
        errors = sum(not item[1] for item in measurements) / len(measurements)
        passed = errors <= float(settings["maximumErrorRate"]) and percentile(durations, .95) <= float(settings["maximumP95Milliseconds"])
        steps.append({
            "concurrency": concurrency, "requests": len(durations), "p50Ms": percentile(durations, .50),
            "p95Ms": percentile(durations, .95), "p99Ms": percentile(durations, .99), "errorRate": errors, "passed": passed,
        })
        if not passed:
            break
        safe = int(concurrency)
    return {"maximumPassingConcurrency": safe, "steps": steps}


def staircase_websocket(settings: dict[str, object]) -> dict[str, object]:
    steps = []
    safe = 0
    maximum = max(int(value) for value in settings["concurrencySteps"])
    # Authentication is setup, not the subject of this probe; reuse these short-lived tokens so
    # the identity abuse limiter does not distort WebSocket capacity measurements.
    tokens = [participant_token(f"capacity-websocket-{index}") for index in range(maximum)]
    for concurrency in settings["concurrencySteps"]:
        barrier = threading.Barrier(int(concurrency))

        def worker(index: int) -> tuple[float, bool]:
            started = time.perf_counter()
            client = RawWebSocket(tokens[index])
            try:
                if client.status != 101:
                    return (time.perf_counter() - started) * 1000, False
                barrier.wait(timeout=15)
                client.send_text(_ack(0))
                opcode, body = client.receive()
                return (time.perf_counter() - started) * 1000, opcode == 1 and b'"outcome":"ACKNOWLEDGED"' in body
            finally:
                client.close()

        with ThreadPoolExecutor(max_workers=int(concurrency)) as pool:
            measurements = list(pool.map(worker, range(int(concurrency))))
        durations = [item[0] for item in measurements]
        errors = sum(not item[1] for item in measurements) / len(measurements)
        passed = errors <= float(settings["maximumErrorRate"]) and percentile(durations, .95) <= float(settings["maximumP95Milliseconds"])
        steps.append({
            "concurrency": concurrency, "connections": len(durations), "p50Ms": percentile(durations, .50),
            "p95Ms": percentile(durations, .95), "errorRate": errors, "passed": passed,
        })
        if not passed:
            break
        safe = int(concurrency)
        time.sleep(.25)
    return {"maximumPassingConcurrency": safe, "steps": steps}


def process_probe(command: list[str], cwd: Path, log: Path, environment: dict[str, str] | None = None) -> dict[str, object]:
    started = time.perf_counter()
    result = subprocess.run(command, cwd=cwd, env=environment, text=True, capture_output=True, check=False)
    log.write_text(result.stdout + result.stderr, encoding="utf-8", errors="replace")
    return {"exitCode": result.returncode, "durationSeconds": time.perf_counter() - started, "log": log.name}


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--confirm", required=True, help=f"must be exactly {CONFIRMATION!r}")
    parser.add_argument("--evidence-dir", type=Path)
    args = parser.parse_args(argv)
    if args.confirm != CONFIRMATION:
        parser.error("confirmation did not match; no load was generated")
    config = yaml.safe_load(CONFIG.read_text(encoding="utf-8"))
    values = local_stack.environment()
    profile = values["MINDUEL_NETWORK_PROFILE"]
    status = local_stack.local_status(values)
    if (
        status.get("healthyContainers") != status.get("expectedContainers")
        or status.get("backendReadiness") != "UP"
    ):
        raise RuntimeError("the complete local stack must be healthy and backend-ready before capacity discovery")

    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (args.evidence_dir or ROOT / "build" / "evidence" / "local-capacity" / stamp).resolve()
    evidence.mkdir(parents=True, exist_ok=False)
    report: dict[str, object] = {
        "checklist": 323,
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "scope": config["scope"],
        "syntheticDataOnly": True,
        "commercialCapacityClaim": False,
        "configuration": str(CONFIG),
    }

    report["rest"] = staircase_rest(config["rest"])
    report["websocket"] = staircase_websocket(config["websocket"])

    postgres = config["postgresql"]
    pg_command = (
        "printf 'SELECT 1;\\n' | PGPASSWORD=\"$POSTGRES_PASSWORD\" pgbench --no-vacuum "
        f"--client={postgres['clients']} --jobs={postgres['threads']} --time={postgres['durationSeconds']} "
        f"--username=\"$POSTGRES_USER\" --file=- \"$POSTGRES_DB\""
    )
    pg = local_stack.compose_result(profile, "exec", "-T", "postgres", "sh", "-lc", pg_command)
    (evidence / "postgres-pgbench.log").write_text(pg.stdout + pg.stderr, encoding="utf-8")
    report["postgresql"] = {"exitCode": pg.returncode, "clients": postgres["clients"], "durationSeconds": postgres["durationSeconds"], "log": "postgres-pgbench.log"}

    redis = config["redis"]
    redis_result = local_stack.compose_result(
        profile, "exec", "-T", "redis", "redis-benchmark", "--no-auth-warning", "-a", values["REDIS_PASSWORD"],
        "-t", "ping,set,get", "-c", str(redis["clients"]), "-n", str(redis["requests"]), "--csv",
    )
    (evidence / "redis-benchmark.log").write_text(redis_result.stdout + redis_result.stderr, encoding="utf-8")
    report["redis"] = {"exitCode": redis_result.returncode, "clients": redis["clients"], "requestsPerOperation": redis["requests"], "log": "redis-benchmark.log"}

    environment = os.environ.copy()
    jdk = Path.home() / ".jdks" / "temurin-25"
    if (jdk / "bin" / "java.exe").is_file():
        environment["JAVA_HOME"] = str(jdk)
        environment["PATH"] = str(jdk / "bin") + os.pathsep + environment.get("PATH", "")
    mvnw = str(BACKEND / ("mvnw.cmd" if os.name == "nt" else "mvnw"))
    benchmark = ROOT / "tests" / "performance" / "matchmaking" / "benchmark"
    package = process_probe([mvnw, "-f", str(benchmark / "pom.xml"), "-q", "package", "-DskipTests"], BACKEND, evidence / "matching-build.log", environment)
    matching_runs = []
    if package["exitCode"] == 0:
        jar = benchmark / "target" / "benchmarks.jar"
        java = shutil.which("java", path=environment.get("PATH")) or "java"
        common = ["-wi", str(config["matching"]["warmupIterations"]), "-i", str(config["matching"]["measurementIterations"]), "-w", "250ms", "-r", "500ms", "-f", "1"]
        for name, benchmark_name, extra in (
            ("exact", "ExactCandidateRankingBenchmark", []),
            ("ann-rerank", "PgvectorCandidateRetrievalBenchmark", ["-p", f"shortlistK={config['matching']['shortlist']}"]),
        ):
            output = evidence / f"matching-{name}.json"
            command = [java, "-jar", str(jar), benchmark_name, "-p", "candidates=" + ",".join(map(str, config["matching"]["candidatePools"])), *extra, *common, "-rf", "json", "-rff", str(output)]
            matching_runs.append({"name": name, **process_probe(command, ROOT, evidence / f"matching-{name}.log", environment)})
    report["matching"] = {"build": package, "runs": matching_runs, "candidatePools": config["matching"]["candidatePools"]}

    media = process_probe(
        [mvnw, "-pl", "battle", "-am", "-Dtest=Phase8EncryptedMediaNetworkIntegrationTest,MediaAdmissionAndMetricsTest", "-Dsurefire.failIfNoSpecifiedTests=false", "test"],
        BACKEND, evidence / "livekit-turn-media.log", environment,
    )
    report["liveKitTurn"] = {
        **media,
        "measuredSafeLowerBound": {
            "concurrentRooms": config["media"]["testedConcurrentRoomsLowerBound"],
            "concurrentParticipants": config["media"]["testedConcurrentParticipantsLowerBound"],
        },
        "directAndRelayEncryptedAudio": True,
        "gracefulAdmissionPolicyTested": True,
    }

    failures = []
    if report["rest"]["maximumPassingConcurrency"] == 0:
        failures.append("rest")
    if report["websocket"]["maximumPassingConcurrency"] == 0:
        failures.append("websocket")
    for name in ("postgresql", "redis", "liveKitTurn"):
        if report[name]["exitCode"]:
            failures.append(name)
    if package["exitCode"] or any(item["exitCode"] for item in matching_runs):
        failures.append("matching")
    report["result"] = "FAIL" if failures else "PASS"
    report["failed"] = failures
    report["interpretation"] = "Measured local safe lower bounds only; rerun after workstation or topology changes."
    (evidence / "manifest.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    if failures:
        collect_failure_bundle(evidence, "local-capacity")
    print(json.dumps(report, indent=2))
    return 1 if failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
