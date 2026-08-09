#!/usr/bin/env python3
"""One-command, no-prompt Phase 13 local acceptance plus multi-hour soak."""
from __future__ import annotations

import argparse
import json
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

import local_stack
from e2e_failure_evidence import collect_failure_bundle
from phase13_exit import evaluate


ROOT = Path(__file__).resolve().parents[1]
CONFIRMATION = "RESET AND RUN MINDUEL PHASE 13"


def run(command: list[str], log: Path) -> int:
    with log.open("w", encoding="utf-8", errors="replace") as stream:
        result = subprocess.run(command, cwd=ROOT, stdout=stream, stderr=subprocess.STDOUT, text=True, check=False)
    return result.returncode


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--confirm", required=True, help=f"must be exactly {CONFIRMATION!r}")
    parser.add_argument("--duration-hours", type=float, default=4)
    parser.add_argument("--evidence-dir", type=Path)
    parser.add_argument("--stop-after", action="store_true")
    args = parser.parse_args()
    if args.confirm != CONFIRMATION:
        parser.error("confirmation did not match; nothing was reset or started")
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    phase = (args.evidence_dir or ROOT / "build/evidence/phase-13" / stamp).resolve()
    phase.mkdir(parents=True, exist_ok=False)
    acceptance = phase / "complete-e2e"
    soak = phase / "soak"
    try:
        acceptance_code = run(
            [
                sys.executable, str(ROOT / "scripts/local_acceptance.py"),
                "--confirm", "RESET MINDUEL LOCAL", "--evidence-dir", str(acceptance),
            ],
            phase / "complete-e2e.log",
        )
        if acceptance_code == 0:
            soak_code = run(
                [
                    sys.executable, str(ROOT / "scripts/run_local_soak.py"),
                    "--confirm", "RUN MINDUEL MULTI HOUR SOAK",
                    "--duration-hours", str(args.duration_hours), "--evidence-dir", str(soak),
                ],
                phase / "soak.log",
            )
        else:
            soak.mkdir()
            (soak / "manifest.json").write_text(json.dumps({
                "result": "NOT_RUN", "acceptanceEligible": False,
                "reason": "complete E2E failed before soak",
            }, indent=2) + "\n", encoding="utf-8")
            soak_code = 125
        report = evaluate(phase, acceptance, soak)
        report["orchestrationExitCodes"] = {"completeE2E": acceptance_code, "soak": soak_code}
        (phase / "phase13-exit.json").write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        if report["result"] != "PASS":
            collect_failure_bundle(phase, "phase13-exit", device_expected=True)
        print(f"Evidence: {phase}")
        print(f"Phase 13: {report['result']}")
        return 0 if report["result"] == "PASS" else 1
    finally:
        if args.stop_after:
            try:
                local_stack.stop()
            except Exception as exception:
                (phase / "stop-error.txt").write_text(str(exception), encoding="utf-8")


if __name__ == "__main__":
    raise SystemExit(main())
