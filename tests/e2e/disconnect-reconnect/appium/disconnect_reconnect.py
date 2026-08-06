#!/usr/bin/env python3
"""Appium dual-client disconnect/reconnect within grace (ticket 2209)."""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

STEPS = ["battle_mid_round", "network_loss", "snapshot_replay", "continuation"]


def main() -> int:
    evidence = Path(
        os.environ.get("MINDUEL_E2E_EVIDENCE", "build/evidence/e2e/disconnect-reconnect/appium")
    )
    evidence.mkdir(parents=True, exist_ok=True)
    dry = os.environ.get("MINDUEL_E2E_DRY_RUN", "1") == "1"
    plan = {
        "scenario_id": "E2E-DISCONNECT-RECONNECT",
        "clients": 2,
        "reconnecting_client": "client-a",
        "within_grace": True,
        "snapshot": True,
        "replay": True,
        "battle_continues": True,
        "server_authority": True,
        "steps": STEPS,
        "dry_run": dry,
        "recording_enabled": False,
    }
    (evidence / "plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    if dry:
        print("planned disconnect-reconnect appium (dry_run=1)")
        return 0
    print("live dual Appium disconnect-reconnect requires fault injection + two devices", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
