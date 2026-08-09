"""Raw RFC 6455 probes against the deployed local participant WebSocket."""
from __future__ import annotations

import base64
import hashlib
import json
import os
import socket
import ssl
import struct
import time
import uuid
from datetime import datetime, timezone

import pytest

from .live_support import ROOT, enabled, participant_token


pytestmark = pytest.mark.skipif(not enabled(), reason="run through scripts/local_acceptance.py")


class RawWebSocket:
    def __init__(self, token: str | None, *, client_version: str = "1.0", path: str = "/ws/battles"):
        context = ssl.create_default_context(cafile=ROOT / "build" / "local-tls" / "ca.crt")
        self.socket = context.wrap_socket(socket.create_connection(("api.minduel.local", 443), timeout=10), server_hostname="api.minduel.local")
        key = base64.b64encode(os.urandom(16)).decode("ascii")
        headers = [
            f"GET {path} HTTP/1.1", "Host: api.minduel.local", "Upgrade: websocket",
            "Connection: Upgrade", f"Sec-WebSocket-Key: {key}", "Sec-WebSocket-Version: 13",
            "Sec-WebSocket-Protocol: minduel.v1", f"X-Minduel-Client-Version: {client_version}",
            f"X-Correlation-Id: {uuid.uuid4()}",
        ]
        if token:
            headers.append("Authorization: Bearer " + token)
        self.socket.sendall(("\r\n".join(headers) + "\r\n\r\n").encode("ascii"))
        response = self._until(b"\r\n\r\n").decode("iso-8859-1")
        self.status = int(response.split(" ", 2)[1])
        self.response_headers = response

    def _until(self, marker: bytes) -> bytes:
        result = bytearray()
        while marker not in result:
            chunk = self.socket.recv(4096)
            if not chunk:
                break
            result.extend(chunk)
        return bytes(result)

    def send_text(self, text: str) -> None:
        payload = text.encode("utf-8")
        mask = os.urandom(4)
        length = len(payload)
        prefix = bytearray([0x81])
        if length < 126:
            prefix.append(0x80 | length)
        elif length <= 0xFFFF:
            prefix.append(0x80 | 126)
            prefix.extend(struct.pack("!H", length))
        else:
            prefix.append(0x80 | 127)
            prefix.extend(struct.pack("!Q", length))
        encoded = bytes(value ^ mask[index % 4] for index, value in enumerate(payload))
        self.socket.sendall(bytes(prefix) + mask + encoded)

    def receive(self) -> tuple[int, bytes]:
        self.socket.settimeout(10)
        first = self.socket.recv(2)
        if len(first) != 2:
            raise AssertionError("WebSocket closed without a complete frame")
        opcode = first[0] & 0x0F
        length = first[1] & 0x7F
        if length == 126:
            length = struct.unpack("!H", self.socket.recv(2))[0]
        elif length == 127:
            length = struct.unpack("!Q", self.socket.recv(8))[0]
        body = bytearray()
        while len(body) < length:
            body.extend(self.socket.recv(length - len(body)))
        return opcode, bytes(body)

    def close(self) -> None:
        self.socket.close()


def _ack(sequence: int, *, battle_id: str | None = None) -> str:
    return json.dumps({
        "schemaVersion": "1.0", "clientCommandId": str(uuid.uuid4()), "type": "ACK",
        "battleId": battle_id or str(uuid.uuid4()), "expectedSequence": sequence,
        "sentAt": datetime.now(timezone.utc).isoformat(),
        "payload": {"acknowledgedSequence": sequence},
    }, separators=(",", ":"))


@pytest.fixture
def access_token() -> str:
    return participant_token()


def test_handshake_rejects_missing_authorization() -> None:
    client = RawWebSocket(None)
    try:
        assert client.status == 401
    finally:
        client.close()
    time.sleep(0.25)


def test_handshake_rejects_incompatible_client_version(access_token: str) -> None:
    client = RawWebSocket(access_token, client_version="0.1")
    try:
        assert client.status == 426
    finally:
        client.close()


def test_authenticated_ack_duplicate_suppression_and_disconnect_recovery_cursor(access_token: str) -> None:
    battle_id = str(uuid.uuid4())
    client = RawWebSocket(access_token)
    try:
        assert client.status == 101
        command = _ack(0, battle_id=battle_id)
        client.send_text(command)
        opcode, body = client.receive()
        assert opcode == 1 and json.loads(body)["outcome"] == "ACKNOWLEDGED"
        client.send_text(command)
        opcode, body = client.receive()
        assert opcode == 1 and json.loads(body)["outcome"] == "DUPLICATE"
    finally:
        client.close()

    # A reconnect cursor is parsed and authorized by the deployed handshake. The complete
    # replay/snapshot assertion uses a seeded real battle in MinduelApplicationTest.
    recovered = RawWebSocket(access_token, path=f"/ws/battles?battleId={battle_id}&afterSequence=0")
    try:
        assert recovered.status == 101
    finally:
        recovered.close()


def test_command_burst_limit_closes_the_live_connection(access_token: str) -> None:
    client = RawWebSocket(access_token)
    try:
        assert client.status == 101
        for sequence in range(25):
            client.send_text(_ack(sequence))
        close_seen = False
        for _ in range(25):
            try:
                opcode, _ = client.receive()
            except (OSError, AssertionError):
                close_seen = True
                break
            if opcode == 8:
                close_seen = True
                break
        assert close_seen, "live socket remained open after the documented burst limit"
    finally:
        client.close()


def test_frame_size_limit_closes_the_live_connection(access_token: str) -> None:
    client = RawWebSocket(access_token)
    try:
        assert client.status == 101
        client.send_text("x" * 17_000)
        opcode, _ = client.receive()
        assert opcode == 8
    finally:
        client.close()
