#!/usr/bin/env python3
"""Fail-closed evaluator for the Phase 13 full-local-operation exit."""
from __future__ import annotations

import argparse
import json
import subprocess
from datetime import datetime, timezone
from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[1]
CONFIG = ROOT / "config" / "phase13-local-exit.yaml"


def load_json(path: Path) -> dict[str, object]:
    if not path.is_file():
        return {}
    return json.loads(path.read_text(encoding="utf-8"))


def evaluate(phase_root: Path, acceptance: Path, soak: Path) -> dict[str, object]:
    config = yaml.safe_load(CONFIG.read_text(encoding="utf-8"))
    acceptance_manifest = load_json(acceptance / "manifest.json")
    soak_manifest = load_json(soak / "manifest.json")
    steps = {str(item.get("name")): item for item in acceptance_manifest.get("steps", [])}
    required_steps = list(config["requiredAcceptanceSteps"])
    missing_steps = [name for name in required_steps if name not in steps]
    failed_steps = [
        name for name in required_steps
        if name in steps and (steps[name].get("exitCode") != 0 or not steps[name].get("required", True))
    ]
    placeholders = []
    for relative in config["authoritativeRuntimeFiles"]:
        path = ROOT / relative
        if not path.is_file():
            placeholders.append({"path": relative, "pattern": "MISSING_FILE"})
            continue
        content = path.read_text(encoding="utf-8", errors="replace")
        for pattern in config["forbiddenRuntimePatterns"]:
            if pattern in content:
                placeholders.append({"path": relative, "pattern": pattern})

    failed_e2e = [item for item in acceptance_manifest.get("steps", []) if item.get("exitCode") != 0]
    failure_manifests = [load_json(path) for path in acceptance.rglob("failure-artifacts/*/manifest.json")]
    failure_labels = {str(item.get("failure")) for item in failure_manifests}
    missing_failure_evidence = [str(item.get("name")) for item in failed_e2e if str(item.get("name")) not in failure_labels]
    invalid_failure_evidence = [
        str(item.get("failure")) for item in failure_manifests if item.get("result") != "PASS"
    ]
    forbidden_audio = [
        str(path.relative_to(phase_root)) for path in phase_root.rglob("*")
        if path.is_file() and path.suffix.lower() in set(config["forbiddenEvidenceExtensions"])
    ]
    git = subprocess.run(
        ["git", "status", "--porcelain"], cwd=ROOT, text=True, capture_output=True, check=False
    )
    commit = subprocess.run(
        ["git", "rev-parse", "HEAD"], cwd=ROOT, text=True, capture_output=True, check=False
    )
    checks = {
        "completeAcceptancePassed": acceptance_manifest.get("result") == "PASS",
        "everyRequiredWorkflowExecuted": not missing_steps and not failed_steps,
        "soakPassed": soak_manifest.get("result") == "PASS",
        "soakWasMultiHour": bool(soak_manifest.get("acceptanceEligible"))
            and float(soak_manifest.get("elapsedSeconds", 0)) >= float(config["minimumSoakHours"]) * 3600,
        "noAuthoritativePlaceholdersOrManualPrompts": not placeholders,
        "everyFailureHasCompleteDiagnostics": not missing_failure_evidence and not invalid_failure_evidence,
        "noAudioEvidence": not forbidden_audio,
        "immutableCleanCommit": git.returncode == 0 and not git.stdout.strip(),
    }
    failures = [name for name, passed in checks.items() if not passed]
    return {
        "schemaVersion": "1.0", "checklist": 326,
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "scope": "full-local-operation-only", "commercialProductionReadiness": False,
        "commit": commit.stdout.strip() if commit.returncode == 0 else None,
        "checks": checks, "missingRequiredSteps": missing_steps, "failedRequiredSteps": failed_steps,
        "placeholderFindings": placeholders,
        "missingFailureEvidence": missing_failure_evidence,
        "invalidFailureEvidence": invalid_failure_evidence,
        "forbiddenAudioEvidence": forbidden_audio,
        "result": "PASS" if not failures else "FAIL", "failedChecks": failures,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--phase-root", type=Path, required=True)
    parser.add_argument("--acceptance-evidence", type=Path, required=True)
    parser.add_argument("--soak-evidence", type=Path, required=True)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    report = evaluate(args.phase_root.resolve(), args.acceptance_evidence.resolve(), args.soak_evidence.resolve())
    output = args.output or args.phase_root / "phase13-exit.json"
    output.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2))
    return 0 if report["result"] == "PASS" else 1


if __name__ == "__main__":
    raise SystemExit(main())
