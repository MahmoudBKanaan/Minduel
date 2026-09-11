#!/usr/bin/env python3
"""Validate local LiveKit/TURN network paths for one Android test topology."""
from __future__ import annotations

import argparse
import json
import shutil
import socket
import subprocess
import sys
from dataclasses import asdict, dataclass
from datetime import datetime, timezone
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]


@dataclass(frozen=True)
class Result:
    path: str
    passed: bool
    detail: str


def run(command: list[str], *, timeout: int = 30) -> subprocess.CompletedProcess[str]:
    return subprocess.run(command, cwd=ROOT, text=True, capture_output=True, timeout=timeout, check=False)


def container_for(service: str) -> str:
    completed = run([
        "docker",
        "ps",
        "--filter",
        "label=com.docker.compose.project=minduel-local",
        "--filter",
        f"label=com.docker.compose.service={service}",
        "--format",
        "{{.ID}}",
    ])
    identifiers = [line.strip() for line in completed.stdout.splitlines() if line.strip()]
    if completed.returncode != 0 or len(identifiers) != 1:
        raise RuntimeError(f"expected one running minduel-local {service} container")
    return identifiers[0]


def turn_allocation(container: str, flags: list[str], port: int, label: str) -> Result:
    flag_text = " ".join(flags)
    command = (
        f'turnutils_uclient {flag_text} -y -u "$TURN_USERNAME" -w "$TURN_PASSWORD" '
        f"-p {port} -n 1 -m 1 172.31.50.11"
    )
    completed = run(["docker", "exec", container, "sh", "-c", command], timeout=45)
    detail = "authenticated allocation and bidirectional packets succeeded"
    if completed.returncode != 0:
        detail = (completed.stderr or completed.stdout).strip()[-500:]
    return Result(label, completed.returncode == 0, detail)


def tcp_probe(host: str, port: int, label: str) -> Result:
    try:
        with socket.create_connection((host, port), timeout=5):
            return Result(label, True, f"TCP connection established to {host}:{port}")
    except OSError as error:
        return Result(label, False, str(error))


def udp_probe(host: str, port: int) -> Result:
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as client:
            client.settimeout(3)
            sent = client.sendto(bytes(20), (host, port))
        return Result(
            "LiveKit direct UDP mapping",
            sent == 20,
            f"sent {sent} byte datagram to advertised {host}:{port}; full ICE selection is checked in the Android battle run",
        )
    except OSError as error:
        return Result("LiveKit direct UDP mapping", False, str(error))


def device_probe(serial: str, host: str, port: int, label: str, udp: bool = False) -> Result:
    flags = ["-u"] if udp else []
    completed = run(
        ["adb", "-s", serial, "shell", "toybox", "nc", *flags, "-z", "-w", "5", host, str(port)],
        timeout=12,
    )
    detail = f"Android device {serial} reached {host}:{port}"
    if completed.returncode != 0:
        detail = (completed.stderr or completed.stdout).strip() or "Android socket probe failed"
    return Result(label, completed.returncode == 0, detail)


def connected_device(serial: str | None) -> str:
    completed = run(["adb", "devices"])
    devices = [
        line.split()[0]
        for line in completed.stdout.splitlines()[1:]
        if line.strip().endswith("\tdevice")
    ]
    if serial:
        if serial not in devices:
            raise RuntimeError(f"adb device {serial} is not connected and authorized")
        return serial
    if len(devices) != 1:
        raise RuntimeError("connect exactly one authorized Android device or pass --serial")
    return devices[0]


def write_evidence(profile: str, serial: str, results: list[Result]) -> Path:
    timestamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    destination = ROOT / "build" / "local-media" / f"{timestamp}-{profile}.json"
    destination.parent.mkdir(parents=True, exist_ok=True)
    payload = {
        "schemaVersion": 1,
        "profile": profile,
        "deviceSerial": serial,
        "recordedAt": datetime.now(timezone.utc).isoformat(),
        "passed": all(result.passed for result in results),
        "results": [asdict(result) for result in results],
    }
    destination.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
    return destination


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--profile", choices=("emulator", "lan"), required=True)
    parser.add_argument("--serial", help="adb serial when more than one device is connected")
    parser.add_argument("--lan-ip", help="required host LAN address for the lan profile")
    arguments = parser.parse_args(argv)

    for executable in ("docker", "adb"):
        if shutil.which(executable) is None:
            parser.error(f"{executable} is required")
    if arguments.profile == "lan" and not arguments.lan_ip:
        parser.error("--lan-ip is required for the lan profile")

    try:
        serial = connected_device(arguments.serial)
        coturn = container_for("coturn")
        host = "10.0.2.2" if arguments.profile == "emulator" else arguments.lan_ip
        host_probe = "127.0.0.1" if arguments.profile == "emulator" else host
        results = [
            tcp_probe(host_probe, 7881, "LiveKit RTC-over-TCP fallback"),
            udp_probe(host_probe, 7882),
            turn_allocation(coturn, [], 3478, "TURN/UDP authenticated allocation"),
            turn_allocation(coturn, ["-t"], 3478, "TURN/TCP authenticated allocation"),
            turn_allocation(coturn, ["-t", "-S"], 5349, "TURN/TLS authenticated allocation"),
            device_probe(serial, host, 7881, "Android to LiveKit RTC/TCP"),
            device_probe(serial, host, 7882, "Android to LiveKit RTC/UDP", udp=True),
            device_probe(serial, host, 3478, "Android to TURN/UDP", udp=True),
            device_probe(serial, host, 5349, "Android to TURN/TLS listener"),
        ]
    except (OSError, RuntimeError, subprocess.TimeoutExpired) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 2

    evidence = write_evidence(arguments.profile, serial, results)
    for result in results:
        print(f"{'PASS' if result.passed else 'FAIL'} {result.path}: {result.detail}")
    print(f"Evidence: {evidence}")
    return 0 if all(result.passed for result in results) else 1


if __name__ == "__main__":
    raise SystemExit(main())
