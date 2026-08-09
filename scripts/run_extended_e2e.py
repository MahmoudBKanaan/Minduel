#!/usr/bin/env python3
"""Run the fail-closed local E2E scenarios for checklist items 311-315."""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

import yaml

import run_android_e2e as android
from e2e_failure_evidence import collect_failure_bundle


ROOT = Path(__file__).resolve().parents[1]
CATALOGUE = ROOT / "config/extended-e2e-scenarios.yaml"


def command(argv: list[str], log: Path, *, cwd: Path = ROOT, timeout: int = 1800) -> tuple[int, str]:
    environment = os.environ.copy()
    jdk = Path.home() / ".jdks/temurin-25"
    if (jdk / "bin/java.exe").is_file():
        environment["JAVA_HOME"] = str(jdk)
        environment["PATH"] = str(jdk / "bin") + os.pathsep + environment.get("PATH", "")
    completed = subprocess.run(
        argv, cwd=cwd, env=environment, text=True, capture_output=True, timeout=timeout, check=False
    )
    output = android.redact(completed.stdout + completed.stderr)
    log.write_text(output, encoding="utf-8")
    return completed.returncode, output


def maven_scenario(name: str, definition: dict[str, object], evidence: Path) -> dict[str, object]:
    module = str(definition.get("module", "battle"))
    selector = str(definition["selector"])
    wrapper = ROOT / "backend" / ("mvnw.cmd" if os.name == "nt" else "mvnw")
    code, output = command(
        [str(wrapper), "-pl", module, "-am", f"-Dtest={selector}", "-Dsurefire.failIfNoSpecifiedTests=false", "test"],
        evidence / "maven.log",
        cwd=ROOT / "backend",
    )
    reports = []
    for report in (ROOT / "backend").glob("*/target/surefire-reports/*.xml"):
        try:
            reports.append(report.read_text(encoding="utf-8", errors="replace"))
        except OSError:
            pass
    sources = []
    for source in (ROOT / "backend" / module / "src/test").rglob("*.java"):
        if source.stem in selector.split(","):
            sources.append(source.read_text(encoding="utf-8", errors="replace"))
    searchable = output + "\n" + "\n".join(reports) + "\n" + "\n".join(sources)
    markers = definition.get("required_markers") or [definition.get("required_marker")]
    missing = [str(marker) for marker in markers if marker and str(marker) not in searchable]
    return {"name": name, "exitCode": code, "missingMarkers": missing, "passed": code == 0 and not missing}


def pair_flow(
    maestro: str, serials: list[str], relative: str, evidence: Path, label: str
) -> list[android.FlowResult]:
    flow = ROOT / relative
    return android.run_pair(maestro, serials, [flow, flow], evidence / label, android.DEFAULT_APP_ID)


def android_context(serials_requested: list[str]) -> tuple[str, str, list[str]]:
    adb = android.require_tool("adb")
    maestro = android.require_tool("maestro")
    return adb, maestro, android.connected_devices(adb, serials_requested)


def device_scenario(name: str, serials_requested: list[str], evidence: Path) -> dict[str, object]:
    adb, maestro, serials = android_context(serials_requested)
    if name == "audio-route-change":
        flows = [
            ROOT / "tests/e2e/audio-route-change/maestro/client-a.yaml",
            ROOT / "tests/e2e/audio-route-change/maestro/client-b.yaml",
        ]
        results: list[android.FlowResult] = []
        routes_seen = {serial: set() for serial in serials}
        for cycle in range(4):
            results.extend(android.run_pair(maestro, serials, flows, evidence / f"cycle-{cycle + 1}", android.DEFAULT_APP_ID))
            for serial in serials:
                android.run([adb, "-s", serial, "shell", "uiautomator", "dump", "/sdcard/minduel-route.xml"], timeout=20)
                hierarchy = android.run([adb, "-s", serial, "exec-out", "cat", "/sdcard/minduel-route.xml"], timeout=20)
                routes_seen[serial].update(re.findall(r"battle-audio-route-([a-z_]+)", hierarchy.stdout))
        capabilities = {}
        for serial in serials:
            dump = android.run([adb, "-s", serial, "shell", "dumpsys", "audio"], timeout=30)
            text = dump.stdout + dump.stderr
            (evidence / f"audio-{serial}.txt").write_text(text, encoding="utf-8", errors="replace")
            capabilities[serial] = {
                "wiredReported": bool(re.search(r"wired|headset|usb.*audio", text, re.I)),
                "bluetoothReported": bool(re.search(r"bluetooth|a2dp|sco", text, re.I)),
                "routesObserved": sorted(routes_seen[serial]),
            }
        required_route_observed = all("speaker" in routes or "earpiece" in routes for routes in routes_seen.values())
        return {
            "name": name,
            "passed": all(item.exit_code == 0 for item in results) and required_route_observed,
            "deviceCapabilities": capabilities,
            "results": [item.__dict__ for item in results],
        }

    pre = pair_flow(maestro, serials, f"tests/e2e/{name}/maestro/pre-{'fault' if name == 'direct-network-reconnect' else 'restart'}.yaml", evidence, "pre")
    if any(item.exit_code != 0 for item in pre):
        return {"name": name, "passed": False, "results": [item.__dict__ for item in pre]}
    fault_started = time.monotonic()
    if name == "direct-network-reconnect":
        target = serials[0]
        try:
            wifi_off = android.run([adb, "-s", target, "shell", "svc", "wifi", "disable"], timeout=20)
            data_off = android.run([adb, "-s", target, "shell", "svc", "data", "disable"], timeout=20)
            if wifi_off.returncode != 0 or data_off.returncode != 0:
                raise RuntimeError("Android radio fault injection was rejected")
            time.sleep(5)
            reachable = android.run([adb, "-s", target, "shell", "ping", "-c", "1", "-W", "2", "api.minduel.local"], timeout=10)
            if reachable.returncode == 0:
                raise RuntimeError("device API remained reachable after network fault injection")
        finally:
            wifi_on = android.run([adb, "-s", target, "shell", "svc", "wifi", "enable"], timeout=20)
            data_on = android.run([adb, "-s", target, "shell", "svc", "data", "enable"], timeout=20)
            if wifi_on.returncode != 0 or data_on.returncode != 0:
                raise RuntimeError("failed to restore Android radios after network fault")
    else:
        lookup = android.run([
            "docker", "ps", "--filter", "label=com.docker.compose.project=minduel-local",
            "--filter", "label=com.docker.compose.service=backend", "--format", "{{.ID}}",
        ])
        containers = [line for line in lookup.stdout.splitlines() if line.strip()]
        if len(containers) != 1:
            raise RuntimeError("expected exactly one running minduel-local backend container")
        restarted = android.run(["docker", "restart", containers[0]], timeout=120)
        if restarted.returncode != 0:
            raise RuntimeError("backend container restart failed")
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline:
            health = android.run(["docker", "inspect", "--format", "{{.State.Health.Status}}", containers[0]])
            if health.stdout.strip() == "healthy":
                break
            time.sleep(2)
        else:
            raise RuntimeError("backend did not become healthy after restart")
    post_name = "post-fault.yaml" if name == "direct-network-reconnect" else "post-restart.yaml"
    post = pair_flow(maestro, serials, f"tests/e2e/{name}/maestro/{post_name}", evidence, "post")
    elapsed = time.monotonic() - fault_started
    results = pre + post
    passed = all(item.exit_code == 0 for item in results) and (name != "direct-network-reconnect" or elapsed < 60)
    return {"name": name, "passed": passed, "faultSeconds": round(elapsed, 3), "results": [item.__dict__ for item in results]}


def main(argv: list[str] | None = None) -> int:
    catalogue = yaml.safe_load(CATALOGUE.read_text(encoding="utf-8"))
    definitions: dict[str, dict[str, object]] = catalogue["scenarios"]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--scenario", action="append", choices=sorted(definitions), required=True)
    parser.add_argument("--serial", action="append", default=[])
    parser.add_argument("--evidence-dir", type=Path)
    args = parser.parse_args(argv)
    destination = (args.evidence_dir or ROOT / "build/evidence/extended-e2e" / datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")).resolve()
    destination.mkdir(parents=True, exist_ok=False)
    results: list[dict[str, object]] = []
    try:
        for name in args.scenario:
            scenario_dir = destination / name
            scenario_dir.mkdir()
            definition = definitions[name]
            if str(definition["layer"]).startswith("backend-") or name == "audio-e2e":
                results.append(maven_scenario(name, definition, scenario_dir))
            else:
                results.append(device_scenario(name, args.serial, scenario_dir))
    except Exception as exception:
        results.append({"name": "orchestration", "passed": False, "error": android.redact(str(exception))})
    passed = bool(results) and all(bool(item.get("passed")) for item in results)
    manifest = {
        "schemaVersion": "1.0", "dryRun": False, "generatedAt": datetime.now(timezone.utc).isoformat(),
        "status": "PASS" if passed else "FAIL", "results": results,
    }
    (destination / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    if not passed:
        device_expected = any(
            not str(definitions[name]["layer"]).startswith("backend-") and name != "audio-e2e"
            for name in args.scenario
        )
        collect_failure_bundle(
            destination, "extended-e2e", serials=args.serial, device_expected=device_expected
        )
    print(f"Evidence: {destination}")
    print(f"Extended E2E: {manifest['status']}")
    return 0 if passed else 1


if __name__ == "__main__":
    raise SystemExit(main())
