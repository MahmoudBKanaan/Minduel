"""E2E battle invariant monitor (ticket 2223 / KB D-011, D-012, D-017, §14).

Fails when event streams show:
  - early score reveal (score visible before BOTH locked)
  - live strike field during battle
  - duplicate round progression
  - divergent sequence numbers between clients
  - duplicate result finalisation
  - duplicate experience award
"""

from __future__ import annotations

from collections import Counter
from dataclasses import dataclass, field
from typing import Any


INVARIANT_CODES = (
    "EARLY_SCORE_REVEAL",
    "LIVE_STRIKE_FIELD",
    "DUPLICATE_ROUND",
    "DIVERGENT_SEQUENCE",
    "DUPLICATE_RESULT",
    "DUPLICATE_EXPERIENCE",
)


@dataclass
class InvariantViolation:
    code: str
    message: str
    detail: dict[str, Any] = field(default_factory=dict)


@dataclass
class InvariantMonitorResult:
    ok: bool
    violations: list[InvariantViolation] = field(default_factory=list)

    def to_dict(self) -> dict[str, Any]:
        return {
            "ok": self.ok,
            "violation_count": len(self.violations),
            "violations": [
                {"code": v.code, "message": v.message, "detail": v.detail} for v in self.violations
            ],
        }


def _as_events(stream: list[dict[str, Any]] | None) -> list[dict[str, Any]]:
    if not stream:
        return []
    return [e for e in stream if isinstance(e, dict)]


def check_early_score_reveal(events: list[dict[str, Any]]) -> list[InvariantViolation]:
    """Score payload visible to a participant before both scores locked for that round."""
    violations: list[InvariantViolation] = []
    locked_rounds: set[Any] = set()
    for ev in events:
        kind = str(ev.get("kind") or ev.get("type") or "")
        round_id = ev.get("round") or ev.get("round_id")
        if kind in {"BOTH_SCORES_LOCKED", "scores_locked", "peer_scores_locked"}:
            locked_rounds.add(round_id)
        if kind in {
            "SCORE_REVEALED",
            "received_score_visible",
            "peer_score_reveal",
            "early_score_show",
        }:
            if round_id not in locked_rounds:
                violations.append(
                    InvariantViolation(
                        code="EARLY_SCORE_REVEAL",
                        message=f"score reveal before lock for round={round_id}",
                        detail={"event": kind, "round": round_id},
                    )
                )
        # Explicit forbidden field during pre-lock phase
        if ev.get("received_score") is not None and round_id not in locked_rounds:
            if kind not in {"PEER_SCORE_SUBMITTED_SELF"}:  # own submit is not opponent reveal
                if ev.get("direction") == "received" or ev.get("revealed") is True:
                    violations.append(
                        InvariantViolation(
                            code="EARLY_SCORE_REVEAL",
                            message="received_score present before both locked",
                            detail={"round": round_id, "kind": kind},
                        )
                    )
    return violations


def check_live_strike_field(events: list[dict[str, Any]]) -> list[InvariantViolation]:
    """Strike totals must not appear in live battle client payloads (D-012)."""
    violations: list[InvariantViolation] = []
    for ev in events:
        phase = str(ev.get("phase") or ev.get("battle_phase") or "live")
        if phase in {"result", "RESULT", "post_battle"}:
            continue
        for key in (
            "strikes",
            "strike_total",
            "strikes_received",
            "live_strikes",
            "automatic_loss",
            "auto_loss",
        ):
            if key in ev and ev.get(key) is not None:
                # allow explicit false only if not "showing"
                if key in {"automatic_loss", "auto_loss"} and ev.get(key) is False:
                    continue
                if ev.get("surface") == "result_page":
                    continue
                violations.append(
                    InvariantViolation(
                        code="LIVE_STRIKE_FIELD",
                        message=f"live strike-related field {key!r} present during battle",
                        detail={"field": key, "phase": phase, "kind": ev.get("kind")},
                    )
                )
    return violations


def check_duplicate_round(events: list[dict[str, Any]]) -> list[InvariantViolation]:
    entered = [
        ev.get("round") or ev.get("round_id")
        for ev in events
        if str(ev.get("kind") or "")
        in {"ROUND_ENTERED", "round_started", "ROUND_STARTED", "advance_round"}
    ]
    counts = Counter(entered)
    violations: list[InvariantViolation] = []
    for round_id, count in counts.items():
        if round_id is not None and count > 1:
            violations.append(
                InvariantViolation(
                    code="DUPLICATE_ROUND",
                    message=f"round {round_id} entered {count} times",
                    detail={"round": round_id, "count": count},
                )
            )
    return violations


def check_divergent_sequence(
    client_a_events: list[dict[str, Any]],
    client_b_events: list[dict[str, Any]],
) -> list[InvariantViolation]:
    """Sequence numbers for the same battle must not diverge between clients."""
    violations: list[InvariantViolation] = []

    def seq_map(events: list[dict[str, Any]]) -> dict[Any, Any]:
        out: dict[Any, Any] = {}
        for ev in events:
            seq = ev.get("sequence") or ev.get("seq") or ev.get("event_seq")
            if seq is None:
                continue
            key = (ev.get("battle_id"), ev.get("kind") or ev.get("type"), ev.get("round"))
            out.setdefault(key, []).append(seq)
        return out

    a_map = seq_map(client_a_events)
    b_map = seq_map(client_b_events)
    shared_keys = set(a_map) & set(b_map)
    for key in shared_keys:
        # Compare ordered sequences for matching event kinds
        if a_map[key] != b_map[key]:
            violations.append(
                InvariantViolation(
                    code="DIVERGENT_SEQUENCE",
                    message=f"divergent sequences for {key}",
                    detail={"key": list(key), "client_a": a_map[key], "client_b": b_map[key]},
                )
            )
    # Also fail if both have max sequence but different max for same battle
    def max_seq(events: list[dict[str, Any]]) -> dict[Any, int]:
        m: dict[Any, int] = {}
        for ev in events:
            bid = ev.get("battle_id")
            seq = ev.get("sequence") or ev.get("seq")
            if bid is None or seq is None:
                continue
            try:
                si = int(seq)
            except (TypeError, ValueError):
                continue
            m[bid] = max(m.get(bid, si), si)
        return m

    ma, mb = max_seq(client_a_events), max_seq(client_b_events)
    for bid in set(ma) & set(mb):
        if ma[bid] != mb[bid] and abs(ma[bid] - mb[bid]) > 0:
            # Only flag when both clients claim a terminal high-water mark mismatch after shared events
            if any(
                str(e.get("kind") or "").upper() in {"RESULT", "BATTLE_RESULT", "FINALIZED"}
                for e in client_a_events + client_b_events
                if e.get("battle_id") == bid
            ):
                violations.append(
                    InvariantViolation(
                        code="DIVERGENT_SEQUENCE",
                        message=f"max sequence mismatch for battle {bid}: {ma[bid]} vs {mb[bid]}",
                        detail={"battle_id": bid, "client_a_max": ma[bid], "client_b_max": mb[bid]},
                    )
                )
    return violations


def check_duplicate_result(events: list[dict[str, Any]]) -> list[InvariantViolation]:
    finals = [
        ev
        for ev in events
        if str(ev.get("kind") or "")
        in {"BATTLE_RESULT", "RESULT_FINALIZED", "battle_finalised", "result_committed"}
    ]
    by_battle: dict[Any, int] = Counter(ev.get("battle_id") for ev in finals)
    violations: list[InvariantViolation] = []
    for battle_id, count in by_battle.items():
        if count > 1:
            violations.append(
                InvariantViolation(
                    code="DUPLICATE_RESULT",
                    message=f"battle {battle_id} finalised {count} times",
                    detail={"battle_id": battle_id, "count": count},
                )
            )
    return violations


def check_duplicate_experience(events: list[dict[str, Any]]) -> list[InvariantViolation]:
    awards = [
        ev
        for ev in events
        if str(ev.get("kind") or "")
        in {"EXPERIENCE_AWARDED", "xp_awarded", "progression_award"}
    ]
    # Key by account + battle
    keys = [
        (ev.get("account_id") or ev.get("account_handle"), ev.get("battle_id"))
        for ev in awards
    ]
    counts = Counter(keys)
    violations: list[InvariantViolation] = []
    for key, count in counts.items():
        if key[0] is not None and count > 1:
            violations.append(
                InvariantViolation(
                    code="DUPLICATE_EXPERIENCE",
                    message=f"experience awarded {count} times for account/battle {key}",
                    detail={"account": key[0], "battle_id": key[1], "count": count},
                )
            )
    return violations


def evaluate_invariants(
    *,
    client_a_events: list[dict[str, Any]] | None = None,
    client_b_events: list[dict[str, Any]] | None = None,
    server_events: list[dict[str, Any]] | None = None,
) -> InvariantMonitorResult:
    a = _as_events(client_a_events)
    b = _as_events(client_b_events)
    s = _as_events(server_events)
    combined = a + b + s
    violations: list[InvariantViolation] = []
    # Early reveal must hold for each participant stream (and any server mirror).
    for stream in (a, b, s):
        violations.extend(check_early_score_reveal(stream))
    violations.extend(check_live_strike_field(a + b))  # live client surfaces only
    # Both clients legitimately receive ROUND_STARTED for the same round — check per client.
    violations.extend(check_duplicate_round(a))
    violations.extend(check_duplicate_round(b))
    violations.extend(check_divergent_sequence(a, b))
    violations.extend(check_duplicate_result(s if s else combined))
    violations.extend(check_duplicate_experience(s if s else combined))
    return InvariantMonitorResult(ok=len(violations) == 0, violations=violations)


def evaluate_from_evidence_payload(payload: dict[str, Any]) -> InvariantMonitorResult:
    """Accept structured evidence dict with client_a/client_b/server event lists."""
    return evaluate_invariants(
        client_a_events=payload.get("client_a") or payload.get("client_a_events"),
        client_b_events=payload.get("client_b") or payload.get("client_b_events"),
        server_events=payload.get("server") or payload.get("server_events"),
    )
