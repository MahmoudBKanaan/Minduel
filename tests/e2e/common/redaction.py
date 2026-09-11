"""Redact sensitive payloads from E2E evidence (KB §5 / NFR telemetry)."""

from __future__ import annotations

import re
from typing import Any

# Patterns that must never appear in captured screenshots metadata, events or DB dumps.
SENSITIVE_PATTERNS = (
    re.compile(r"(?i)bearer\s+[a-z0-9\-._~+/]+=*"),
    re.compile(r"(?i)eyJ[a-zA-Z0-9_-]+\.[a-zA-Z0-9_-]+\.[a-zA-Z0-9_-]+"),  # JWT
    re.compile(r"(?i)password\s*[:=]\s*\S+"),
    re.compile(r"(?i)refresh[_-]?token\s*[:=]\s*\S+"),
    re.compile(r"(?i)id_token\s*[:=]\s*\S+"),
    re.compile(r"[a-zA-Z0-9._%+-]+@(?!example\.test|minduel\.test)[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}"),
    re.compile(r"(?i)account_id\s*[:=]\s*[0-9a-f-]{36}"),
)


REDACTED = "[REDACTED]"


def redact_text(value: str) -> str:
    out = value
    for pattern in SENSITIVE_PATTERNS:
        out = pattern.sub(REDACTED, out)
    return out


def redact_structure(data: Any) -> Any:
    if isinstance(data, str):
        return redact_text(data)
    if isinstance(data, dict):
        blocked_keys = {
            "password",
            "token",
            "access_token",
            "refresh_token",
            "id_token",
            "authorization",
            "email",
            "email_ciphertext",
            "raw_vector",
            "affinity_vector",
            "phone",
        }
        result = {}
        for key, val in data.items():
            if str(key).lower() in blocked_keys or str(key).lower().endswith("_token"):
                result[key] = REDACTED
            else:
                result[key] = redact_structure(val)
        return result
    if isinstance(data, list):
        return [redact_structure(x) for x in data]
    return data


def assert_no_sensitive_payload(text: str) -> None:
    for pattern in SENSITIVE_PATTERNS:
        if pattern.search(text):
            raise AssertionError(f"sensitive payload matched pattern {pattern.pattern!r}")
