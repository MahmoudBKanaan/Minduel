#!/usr/bin/env python3
"""Collect redacted, audio-free diagnostics for every failed local E2E execution."""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import local_stack


ROOT = Path(__file__).resolve().parents[1]
AUDIO_SUFFIXES = {".aac", ".flac", ".m4a", ".mp3", ".ogg", ".opus", ".pcm", ".wav"}
SENSITIVE = (
    (re.compile(r"(?i)(authorization\s*[:=]\s*bearer\s+)\S+"), r"\1[REDACTED]"),
    (re.compile(r"(?i)(bearer\s+)\S+"), r"\1[REDACTED]"),
    (re.compile(r"eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+"), "[REDACTED_JWT]"),
    (re.compile(r"(?i)((?:password|secret|token|key)\s*[:=]\s*)[^\s,;]+"), r"\1[REDACTED]"),
)


def redact(value: str, environment: dict[str, str] | None = None) -> str:
    result = value
    for pattern, replacement in SENSITIVE:
        result = pattern.sub(replacement, result)
    for name, secret in (environment or {}).items():
        if len(secret) >= 8 and any(marker in name.upper() for marker in ("PASSWORD", "SECRET", "TOKEN", "_KEY")):
            result = result.replace(secret, "[REDACTED]")
    return result


def write_text(path: Path, value: str, environment: dict[str, str]) -> None:
    path.write_text(redact(value, environment), encoding="utf-8", errors="replace")


def adb_devices(adb: str) -> list[str]:
    result = subprocess.run([adb, "devices"], text=True, capture_output=True, check=False, timeout=20)
    return sorted(
        fields[0] for line in result.stdout.splitlines()[1:]
        if len(fields := line.split()) >= 2 and fields[1] == "device"
    )


def device_artifacts(directory: Path, serials: list[str], environment: dict[str, str]) -> list[dict[str, Any]]:
    adb = shutil.which("adb")
    if not adb:
        return []
    selected = serials or adb_devices(adb)
    artifacts = []
    for serial in selected:
        safe = re.sub(r"[^A-Za-z0-9_.-]", "_", serial)
        screenshot = subprocess.run(
            [adb, "-s", serial, "exec-out", "screencap", "-p"], capture_output=True, check=False, timeout=30
        )
        screenshot_path = directory / f"device-{safe}.png"
        if screenshot.returncode == 0 and screenshot.stdout.startswith(b"\x89PNG"):
            screenshot_path.write_bytes(screenshot.stdout)
        remote_video = f"/sdcard/minduel-failure-{safe}.mp4"
        video = subprocess.run(
            [adb, "-s", serial, "shell", "screenrecord", "--time-limit", "5", remote_video],
            text=True, capture_output=True, check=False, timeout=15,
        )
        video_path = directory / f"device-{safe}-terminal-state.mp4"
        pulled = subprocess.run(
            [adb, "-s", serial, "pull", remote_video, str(video_path)],
            text=True, capture_output=True, check=False, timeout=30,
        )
        subprocess.run([adb, "-s", serial, "shell", "rm", remote_video], capture_output=True, check=False, timeout=20)
        logcat = subprocess.run(
            [adb, "-s", serial, "logcat", "-d", "-t", "1500"], text=True, capture_output=True, check=False, timeout=30
        )
        write_text(directory / f"device-{safe}-logcat.txt", logcat.stdout + logcat.stderr, environment)
        artifacts.append({
            "serial": serial,
            "screenshot": screenshot_path.name if screenshot_path.is_file() else None,
            "silentTerminalVideo": video_path.name if pulled.returncode == 0 and video_path.is_file() else None,
            "logcat": f"device-{safe}-logcat.txt",
            "audioCaptured": False,
        })
    return artifacts


def database_references(values: dict[str, str]) -> dict[str, Any]:
    profile = values["MINDUEL_NETWORK_PROFILE"]
    queries = {
        "schemaVersion": "SELECT version FROM public.flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1",
        "seedVersion": "SELECT min(seed_version) FROM minduel.local_seed_manifest",
        "latestBattleId": "SELECT id::text FROM minduel.battle ORDER BY created_at DESC LIMIT 1",
        "latestReservationId": "SELECT id::text FROM minduel.match_reservation ORDER BY reserved_at DESC LIMIT 1",
        "activeBattles": "SELECT count(*) FROM minduel.battle WHERE state IN ('LOBBY','ACTIVE','SCORING','RECOVERING')",
        "activeReservations": "SELECT count(*) FROM minduel.match_reservation WHERE state IN ('RESERVED','ACCEPTED')",
        "expiredActiveReservations": "SELECT count(*) FROM minduel.match_reservation WHERE state IN ('RESERVED','ACCEPTED') AND expires_at <= CURRENT_TIMESTAMP",
        "outboxPending": "SELECT count(*) FROM minduel.outbox_event WHERE status='PENDING'",
    }
    return {name: local_stack.diagnostic_scalar(profile, values, query) for name, query in queries.items()}


def collect_failure_bundle(
    parent: Path,
    label: str,
    *,
    serials: list[str] | None = None,
    device_expected: bool = False,
) -> dict[str, Any]:
    safe_label = re.sub(r"[^A-Za-z0-9_.-]", "_", label)
    directory = parent / "failure-artifacts" / safe_label
    directory.mkdir(parents=True, exist_ok=True)
    errors = []
    environment: dict[str, str] = {}
    devices: list[dict[str, Any]] = []
    database: dict[str, Any] = {}
    try:
        environment = local_stack.environment()
        profile = environment["MINDUEL_NETWORK_PROFILE"]
        for filename, arguments in {
            "compose-ps.json": ("ps", "--format", "json"),
            "compose-stats.txt": ("stats", "--no-stream"),
            "container-logs-15m.txt": ("logs", "--since", "15m", "--timestamps", "--no-color"),
            "trace-excerpt-15m.txt": ("logs", "--since", "15m", "--no-color", "otel-collector"),
        }.items():
            result = local_stack.compose_result(profile, *arguments)
            write_text(directory / filename, result.stdout + result.stderr, environment)
        database = database_references(environment)
        (directory / "database-state-references.json").write_text(
            json.dumps(database, indent=2, sort_keys=True) + "\n", encoding="utf-8"
        )
    except Exception as exception:  # evidence collection must preserve the original failure
        errors.append("container/database diagnostics: " + redact(str(exception), environment))
    try:
        devices = device_artifacts(directory, serials or [], environment)
    except Exception as exception:
        errors.append("device diagnostics: " + redact(str(exception), environment))

    existing_video = [str(path.relative_to(parent)) for path in parent.rglob("*.mp4")]
    existing_traces = [str(path.relative_to(parent)) for path in parent.rglob("*.zip") if "trace" in path.name.lower()]
    audio = [str(path.relative_to(parent)) for path in parent.rglob("*") if path.is_file() and path.suffix.lower() in AUDIO_SUFFIXES]
    def nonempty(path: Path) -> bool:
        return path.is_file() and path.stat().st_size > 0

    required = {
        "containerDiagnostics": nonempty(directory / "compose-ps.json"),
        "logExcerpt": nonempty(directory / "container-logs-15m.txt"),
        "traceExcerpt": nonempty(directory / "trace-excerpt-15m.txt"),
        "databaseStateReferences": nonempty(directory / "database-state-references.json"),
        "deviceScreenshot": (not device_expected) or any(item.get("screenshot") for item in devices),
        "silentVideoWhereAppropriate": (not device_expected) or any(item.get("silentTerminalVideo") for item in devices) or bool(existing_video),
        "noAudioContent": not audio,
    }
    manifest = {
        "schemaVersion": "1.0", "checklist": 325, "failure": label,
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "requiredEvidence": required, "devices": devices, "databaseStateReferences": database,
        "existingVideoArtifacts": existing_video, "existingTraceArchives": existing_traces,
        "audioArtifacts": audio, "audioCaptured": False, "collectionErrors": errors,
        "result": "PASS" if all(required.values()) else "FAIL",
    }
    (directory / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    return manifest


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("evidence_dir", type=Path)
    parser.add_argument("--label", default="failed-e2e")
    parser.add_argument("--serial", action="append", default=[])
    parser.add_argument("--device-expected", action="store_true")
    args = parser.parse_args()
    manifest = collect_failure_bundle(
        args.evidence_dir.resolve(), args.label, serials=args.serial, device_expected=args.device_expected
    )
    print(json.dumps(manifest, indent=2))
    return 0 if manifest["result"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
