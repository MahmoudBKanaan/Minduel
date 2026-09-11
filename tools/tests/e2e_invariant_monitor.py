#!/usr/bin/env python3
"""CLI for E2E invariant monitor (ticket 2223).

Reads redacted event JSON and exits non-zero on any battle integrity violation.
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
E2E_ROOT = ROOT / "tests" / "e2e"
sys.path.insert(0, str(E2E_ROOT))

from common.invariant_monitor import (  # noqa: E402
    INVARIANT_CODES,
    evaluate_from_evidence_payload,
    evaluate_invariants,
)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--events-json",
        type=Path,
        help="JSON file with client_a, client_b, server event arrays",
    )
    parser.add_argument(
        "--self-check",
        action="store_true",
        help="Run built-in synthetic violation samples (no product E2E)",
    )
    args = parser.parse_args(argv)

    if args.self_check:
        bad = evaluate_invariants(
            client_a_events=[
                {"kind": "received_score_visible", "round": 1, "direction": "received"},
                {"kind": "ROUND_STARTED", "round": 2},
                {"kind": "ROUND_STARTED", "round": 2},
                {"phase": "live", "strikes": 1},
            ],
            client_b_events=[{"kind": "ROUND_STARTED", "round": 2, "sequence": 1, "battle_id": "b1"}],
            server_events=[
                {"kind": "BATTLE_RESULT", "battle_id": "b1"},
                {"kind": "BATTLE_RESULT", "battle_id": "b1"},
                {"kind": "EXPERIENCE_AWARDED", "account_id": "a", "battle_id": "b1"},
                {"kind": "EXPERIENCE_AWARDED", "account_id": "a", "battle_id": "b1"},
            ],
        )
        print(json.dumps(bad.to_dict(), indent=2))
        codes = {v.code for v in bad.violations}
        expected = set(INVARIANT_CODES) - {"DIVERGENT_SEQUENCE"}  # may or may not fire
        if not bad.ok and codes >= {
            "EARLY_SCORE_REVEAL",
            "LIVE_STRIKE_FIELD",
            "DUPLICATE_ROUND",
            "DUPLICATE_RESULT",
            "DUPLICATE_EXPERIENCE",
        }:
            print("self-check: correctly detected required invariant failures")
            return 0
        print("self-check: missing expected violations", file=sys.stderr)
        return 1

    if not args.events_json or not args.events_json.is_file():
        parser.error("--events-json required unless --self-check")
    payload = json.loads(args.events_json.read_text(encoding="utf-8"))
    result = evaluate_from_evidence_payload(payload)
    print(json.dumps(result.to_dict(), indent=2, sort_keys=True))
    return 0 if result.ok else 2


if __name__ == "__main__":
    sys.exit(main())
