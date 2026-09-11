"""Hostile requests against the deployed local participant boundary (checklist 322)."""
from __future__ import annotations

import json
import uuid
from datetime import datetime, timezone
from urllib.parse import quote

import pytest

from .live_support import enabled, participant_token, request_json
from .test_live_websocket_contract import RawWebSocket


pytestmark = pytest.mark.skipif(not enabled(), reason="run through scripts/run_local_security_negative.py")
API = "https://api.minduel.local"
SENSITIVE = {"striketotal", "strikes", "automaticloss", "opponentscore", "privateidentity", "reportnotes"}


def auth(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


def flattened_keys(value: object) -> set[str]:
    if isinstance(value, dict):
        return {str(key).replace("_", "").lower() for key in value} | {
            nested for child in value.values() for nested in flattened_keys(child)
        }
    if isinstance(value, list):
        return {nested for child in value for nested in flattened_keys(child)}
    return set()


def test_magic_link_requests_do_not_enumerate_accounts() -> None:
    bodies = []
    for label in ("existing-shaped", "unknown-shaped"):
        status, _, payload = request_json(
            "POST",
            f"{API}/v1/auth/magic-link",
            headers={"Idempotency-Key": f"security-enumeration-{uuid.uuid4()}"},
            body={
                "email": f"security-{label}-{uuid.uuid4().hex}@example.invalid",
                "language": "en",
                "redirectNonce": uuid.uuid4().hex,
            },
        )
        assert status == 202
        assert isinstance(payload, dict)
        bodies.append((set(payload), payload.get("accepted"), type(payload.get("cooldownSeconds"))))
    assert bodies[0] == bodies[1], "response shape or acceptance signal permits account enumeration"


def test_session_idor_cannot_revoke_another_accounts_session() -> None:
    owner = participant_token(f"security-owner-{uuid.uuid4()}")
    attacker = participant_token(f"security-attacker-{uuid.uuid4()}")
    status, _, payload = request_json("GET", f"{API}/v1/sessions", headers=auth(owner))
    assert status == 200 and isinstance(payload, dict) and payload.get("sessions")
    session_id = payload["sessions"][0]["sessionId"]

    status, _, denial = request_json(
        "DELETE",
        f"{API}/v1/sessions/{session_id}",
        headers={**auth(attacker), "Idempotency-Key": f"security-idor-{uuid.uuid4()}"},
    )
    assert status in {403, 404}
    assert not (flattened_keys(denial) & SENSITIVE)
    status, _, after = request_json("GET", f"{API}/v1/sessions", headers=auth(owner))
    assert status == 200
    assert session_id in {item["sessionId"] for item in after["sessions"]}


def test_unknown_battle_id_is_not_an_idor_or_disclosure_oracle() -> None:
    token = participant_token(f"security-battle-{uuid.uuid4()}")
    status, _, payload = request_json(
        "GET", f"{API}/v1/battles/{uuid.uuid4()}/snapshot?afterSequence=0", headers=auth(token)
    )
    assert status in {403, 404}
    assert not (flattened_keys(payload) & SENSITIVE)


def test_oversized_profile_payload_is_rejected_safely() -> None:
    token = participant_token(f"security-payload-{uuid.uuid4()}")
    status, _, payload = request_json(
        "PATCH",
        f"{API}/v1/profile",
        headers={**auth(token), "Idempotency-Key": f"security-payload-{uuid.uuid4()}"},
        body={"version": 0, "alias": "A" * 70_000},
    )
    assert status in {400, 413, 422}
    assert status < 500
    assert "A" * 100 not in json.dumps(payload)


@pytest.mark.parametrize(
    "attack",
    ["' OR 1=1 --", "${jndi:ldap://127.0.0.1/x}", "<script>alert(1)</script>", "../../etc/passwd"],
)
def test_catalogue_search_treats_injection_strings_as_data(attack: str) -> None:
    token = participant_token(f"security-search-{uuid.uuid4()}")
    status, _, payload = request_json(
        "GET", f"{API}/v1/competitions?language=en&limit=20&search={quote(attack)}", headers=auth(token)
    )
    assert status in {200, 400}
    assert status < 500
    assert not (flattened_keys(payload) & SENSITIVE)


def test_forged_score_command_cannot_apply_to_an_unowned_battle() -> None:
    token = participant_token(f"security-forgery-{uuid.uuid4()}")
    client = RawWebSocket(token)
    try:
        assert client.status == 101
        command = {
            "schemaVersion": "1.0",
            "clientCommandId": str(uuid.uuid4()),
            "type": "SUBMIT_PEER_SCORE",
            "battleId": str(uuid.uuid4()),
            "expectedSequence": 0,
            "sentAt": datetime.now(timezone.utc).isoformat(),
            "payload": {"roundNumber": 1, "answerTurnId": str(uuid.uuid4()), "score": 10},
        }
        client.send_text(json.dumps(command, separators=(",", ":")))
        try:
            opcode, body = client.receive()
        except (OSError, AssertionError):
            return  # Server closed the forged command connection.
        assert opcode == 8 or b'"outcome":"APPLIED"' not in body
    finally:
        client.close()
