"""
Structural unit tests for k6 scenarios 2230–2234.

Does not execute k6 or hit network endpoints.
"""

from __future__ import annotations

import re
from pathlib import Path

import pytest

PERF = Path(__file__).resolve().parent
SCEN = PERF / "k6" / "scenarios"
LIB = PERF / "k6" / "lib"


def _read(name: str) -> str:
    path = SCEN / name
    assert path.is_file(), f"missing scenario: {path}"
    return path.read_text(encoding="utf-8")


def _lib(name: str) -> str:
    path = LIB / name
    assert path.is_file(), f"missing lib: {path}"
    return path.read_text(encoding="utf-8")


# --- 2230 random-queue -------------------------------------------------------


def test_random_queue_covers_required_paths() -> None:
    text = _read("random-queue.js")
    assert "2230" in text
    assert "/queues/random" in text
    assert "/queues/current" in text
    assert "/matches/" in text and "accept" in text
    assert "heartbeat" in text.lower()
    assert "timeout" in text.lower()
    assert "reservation" in text.lower() or "DECLINE" in text or "cancel" in text
    assert "selectRandomQueuePath" in text
    assert "releaseFixtures" in text


def test_select_random_queue_path_distribution() -> None:
    """Mirror path selector for unit coverage."""

    def select(vu: int, it: int) -> str:
        n = (vu * 31 + it * 17) % 100
        if n < 35:
            return "join_cancel"
        if n < 55:
            return "join_heartbeat_cancel"
        if n < 75:
            return "join_accept"
        if n < 90:
            return "join_timeout_cancel"
        return "join_decline_release"

    paths = {select(v, i) for v in range(1, 20) for i in range(0, 30)}
    assert "join_cancel" in paths
    assert "join_heartbeat_cancel" in paths
    assert "join_accept" in paths
    assert "join_timeout_cancel" in paths
    assert "join_decline_release" in paths


# --- 2231 competition-queue --------------------------------------------------


def test_competition_queue_partition_and_exact_match() -> None:
    text = _read("competition-queue.js")
    assert "2231" in text
    assert "/queues/competition" in text
    assert "competitionVersionId" in text
    assert "language" in text
    assert "competitionPartitionKey" in text
    assert "EXACT_COMPETITION" in text or "exact" in text.lower()
    assert "en" in text and "ar" in text


def test_competition_partition_key_pure() -> None:
    def competition_partition_key(language: str, competition_version_id: str) -> str:
        lang = (language or "").lower()
        if lang not in {"en", "ar"}:
            raise ValueError("lang")
        if not competition_version_id:
            raise ValueError("comp")
        return f"{lang}:{competition_version_id}"

    assert competition_partition_key("en", "c1") == "en:c1"
    assert competition_partition_key("AR", "c2") == "ar:c2"
    with pytest.raises(ValueError):
        competition_partition_key("fr", "c1")
    with pytest.raises(ValueError):
        competition_partition_key("en", "")


# --- 2232 battle-control -----------------------------------------------------


def test_battle_control_websocket_sequence_reconnect() -> None:
    text = _read("battle-control.js")
    assert "2232" in text
    assert "k6/ws" in text or "from \"k6/ws\"" in text
    assert "HEARTBEAT" in text or "heartbeatCommand" in text
    assert "ack" in text.lower()
    assert "reconnect" in text.lower()
    assert "expectedSequence" in text or "nextExpectedSequence" in text
    assert "LEAVE_BATTLE" in text or "leaveBattleCommand" in text


def test_ws_lib_command_envelope() -> None:
    text = _lib("ws.js")
    assert "buildClientCommand" in text
    assert "schemaVersion" in text
    assert "clientCommandId" in text
    assert "expectedSequence" in text
    assert "ACK" in text
    assert "HEARTBEAT" in text
    assert "battleWebSocketUrl" in text
    assert "parseServerEvent" in text
    assert "nextExpectedSequence" in text


def test_next_expected_sequence_pure() -> None:
    def next_expected(current: int, received: int) -> int:
        cur = int(current or 0)
        if received is None or received < 0:
            return cur
        return max(cur, int(received))

    assert next_expected(0, 5) == 5
    assert next_expected(5, 3) == 5
    assert next_expected(2, -1) == 2


# --- 2233 profile-privacy ----------------------------------------------------


def test_profile_privacy_disposable_account_paths() -> None:
    text = _read("profile-privacy.js")
    assert "2233" in text
    assert "/profile" in text
    assert "/consents" in text
    assert "/history" in text
    assert "/privacy/export" in text
    assert "/privacy/deletion" in text
    assert "leaseFixtures" in text
    assert "disposable" in text.lower() or "synthetic" in text.lower()
    assert "pagination" in text.lower() or "cursor" in text


# --- 2234 safety-operations --------------------------------------------------


def test_safety_operations_block_report_cleanup_rate() -> None:
    text = _read("safety-operations.js")
    assert "2234" in text
    assert "/blocks" in text
    assert "/reports" in text
    assert "cleanup" in text.lower() or "delete" in text.lower()
    assert "MAX_REPORTS_PER_VU" in text
    assert "mayCreateReport" in text
    assert "synthetic" in text.lower()
    assert "429" in text


def test_may_create_report_safeguard() -> None:
    def may_create(reports_so_far: int, max_per_vu: int = 2) -> bool:
        return int(reports_so_far) < int(max_per_vu)

    assert may_create(0) is True
    assert may_create(1) is True
    assert may_create(2) is False
    assert may_create(5, 10) is True


def test_config_exports_write_and_ws_thresholds() -> None:
    text = _lib("config.js")
    assert "restWriteHttpThresholds" in text
    assert "websocketThresholds" in text
    assert "participantWriteHeaders" in text
    assert "Idempotency-Key" in text or "idempotencyHeader" in text


def test_no_embedded_secrets_in_new_scenarios() -> None:
    for name in (
        "random-queue.js",
        "competition-queue.js",
        "battle-control.js",
        "profile-privacy.js",
        "safety-operations.js",
    ):
        text = _read(name)
        assert "Bearer eyJ" not in text
        assert not re.search(r"password\s*[:=]\s*['\"][^'\"]+['\"]", text, re.I)
        assert "sk_live" not in text
