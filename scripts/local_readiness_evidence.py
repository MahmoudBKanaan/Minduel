#!/usr/bin/env python3
"""Collect redaction-safe local-readiness evidence without claiming unavailable gates passed."""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

import local_stack


ROOT = Path(__file__).resolve().parents[1]


def command(argv: list[str], cwd: Path = ROOT) -> dict[str, object]:
    try:
        result = subprocess.run(argv, cwd=cwd, capture_output=True, text=True, timeout=60, check=False)
        output = (result.stdout or result.stderr).strip().splitlines()
        return {"available": result.returncode == 0, "exitCode": result.returncode, "version": output[0] if output else ""}
    except (OSError, subprocess.TimeoutExpired) as error:
        return {"available": False, "error": str(error)}


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def configuration_hash() -> str:
    digest = hashlib.sha256()
    paths = [
        ROOT / "infrastructure/compose/compose.yaml",
        ROOT / "infrastructure/compose/compose.emulator.yaml",
        ROOT / "infrastructure/compose/compose.lan.yaml",
        ROOT / "infrastructure/reverse-proxy/nginx.conf",
        ROOT / "infrastructure/compose/.env.local",
    ]
    for path in sorted(paths):
        if path.is_file():
            digest.update(str(path.relative_to(ROOT)).encode())
            digest.update(path.read_bytes())
    return digest.hexdigest()


def image_digests() -> list[dict[str, str]]:
    try:
        values = local_stack.environment()
        result = local_stack.compose_result(values["MINDUEL_NETWORK_PROFILE"], "ps", "--format", "json")
    except Exception:
        return []
    records: list[dict[str, str]] = []
    for line in result.stdout.splitlines():
        try:
            item = json.loads(line)
        except json.JSONDecodeError:
            continue
        image = str(item.get("Image") or "")
        inspect = subprocess.run(["docker", "image", "inspect", image], capture_output=True, text=True, check=False)
        try:
            inspected = json.loads(inspect.stdout)[0] if inspect.returncode == 0 else {}
        except (json.JSONDecodeError, IndexError):
            inspected = {}
        records.append(
            {
                "service": str(item.get("Service") or item.get("Name") or ""),
                "image": image,
                "imageId": str(inspected.get("Id") or image),
                "repoDigests": inspected.get("RepoDigests") or [],
            }
        )
    return records


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--evidence-dir", type=Path)
    parser.add_argument("--dashboard-snapshot", action="append", type=Path, default=[])
    parser.add_argument("--known-limitation", action="append", default=[])
    args = parser.parse_args()
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (args.evidence_dir or ROOT / "build/evidence/local-readiness" / stamp).resolve()
    evidence.mkdir(parents=True, exist_ok=False)
    commit = command(["git", "rev-parse", "HEAD"])
    porcelain = subprocess.run(["git", "status", "--porcelain"], cwd=ROOT, capture_output=True, text=True, check=False).stdout
    pinned_python = ROOT / "build/local-ci-tools/python313/python.exe"
    pinned_node = ROOT / "build/local-ci-tools/node/node.exe"
    pinned_pnpm = ROOT / "build/local-ci-tools/pnpm-global/pnpm.cmd"
    tools = {
        "python": command([str(pinned_python if pinned_python.is_file() else Path(sys.executable)), "--version"]),
        "git": command(["git", "--version"]),
        "java": command(["java", "-version"]),
        "maven": command([str(ROOT / "backend" / ("mvnw.cmd" if os.name == "nt" else "mvnw")), "--version"], ROOT / "backend"),
        "node": command([str(pinned_node) if pinned_node.is_file() else "node", "--version"]),
        "pnpm": command([str(pinned_pnpm) if pinned_pnpm.is_file() else ("pnpm.cmd" if os.name == "nt" else "pnpm"), "--version"]),
        "docker": command(["docker", "--version"]),
        "compose": command(["docker", "compose", "version"]),
        "adb": command(["adb", "version"]),
    }
    for scanner in ("gitleaks", "trivy", "semgrep", "checkov", "mobsfscan", "terraform", "tflint", "opa"):
        tools[scanner] = command([scanner, "--version"])
    try:
        runtime = local_stack.local_status(local_stack.environment())
    except Exception as error:
        runtime = {"error": str(error)}
    snapshots = evidence / "snapshots"
    snapshots.mkdir()
    copied_snapshots = []
    for source in args.dashboard_snapshot:
        source = source.resolve()
        if source.is_file() and source.suffix.lower() == ".png":
            target = snapshots / source.name
            shutil.copy2(source, target)
            copied_snapshots.append({"path": str(target.relative_to(evidence)), "sha256": sha256_file(target)})
    reports = []
    for pattern in ("build/local-ci/**/summary.json", "build/evidence/**/manifest.json", "backend/*/target/surefire-reports/*.xml", "admin-web/test-results/**/*.xml", "android/**/build/reports/**/*"):
        for path in ROOT.glob(pattern):
            if path.is_file() and evidence not in path.parents:
                reports.append({"path": str(path.relative_to(ROOT)).replace("\\", "/"), "sha256": sha256_file(path)})
    bundled_reports = []
    clean_clone_runs = sorted((ROOT / "build/evidence/clean-clone").glob("*/manifest.json"))
    if clean_clone_runs:
        source_run = clean_clone_runs[-1].parent
        target_run = evidence / "reports" / "clean-clone"
        shutil.copytree(source_run, target_run)
        for path in target_run.rglob("*"):
            if path.is_file():
                bundled_reports.append(
                    {"path": str(path.relative_to(evidence)).replace("\\", "/"), "sha256": sha256_file(path)}
                )
    limitations = list(args.known_limitation)
    if porcelain:
        limitations.append("The source workspace is dirty; use the ephemeral candidate commit from the clean-clone run as the tested revision.")
    missing_scanners = [name for name in ("gitleaks", "trivy", "semgrep", "checkov", "mobsfscan", "terraform", "tflint", "opa") if not tools[name]["available"]]
    if missing_scanners:
        limitations.append("Unavailable acceptance tools: " + ", ".join(missing_scanners) + ".")
    devices = subprocess.run(["adb", "devices"], capture_output=True, text=True, check=False).stdout
    authorized = [fields[0] for line in devices.splitlines()[1:] if len(fields := line.split()) >= 2 and fields[1] == "device"]
    if len(authorized) != 2:
        limitations.append(f"Manual two-device acceptance not performed: exactly two authorized devices required; observed {len(authorized)}.")
    if not copied_snapshots:
        limitations.append("No rendered dashboard snapshot was available for this bundle.")
    limitations = list(dict.fromkeys(limitations))
    manifest = {
        "schemaVersion": "1.0",
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "commitId": commit.get("version"),
        "workingTreeClean": not bool(porcelain),
        "configurationSha256": configuration_hash(),
        "toolVersions": tools,
        "imageDigests": image_digests(),
        "migrationVersion": runtime.get("schemaVersion"),
        "seedVersion": runtime.get("seededContentVersion") or runtime.get("seedVersion"),
        "runtimeStatus": runtime,
        "testReports": sorted(reports, key=lambda item: item["path"]),
        "bundledReports": sorted(bundled_reports, key=lambda item: item["path"]),
        "snapshots": copied_snapshots,
        "knownLimitations": limitations,
        "result": "PASS" if not limitations else "INCOMPLETE",
    }
    (evidence / "manifest.json").write_text(json.dumps(manifest, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    (evidence / "known-limitations.md").write_text("# Known limitations\n\n" + "\n".join(f"- {item}" for item in limitations) + "\n", encoding="utf-8")
    # The command and interpreter are repository-controlled, and the evidence path is passed as
    # one argv element with no shell. Semgrep cannot infer that this call has no injection surface.
    # nosemgrep
    subprocess.run(
        [sys.executable, str(ROOT / "tools/evidence/write_evidence_manifest.py"), str(evidence)],  # nosemgrep
        cwd=ROOT,
        check=True,
    )
    print(evidence)
    return 0 if manifest["result"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
