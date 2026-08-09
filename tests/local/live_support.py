"""Network-only helpers for the destructive, clean-volume local acceptance suite."""
from __future__ import annotations

import base64
import hashlib
import hmac
import json
import os
import ssl
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path
from typing import Any

import yaml


ROOT = Path(__file__).resolve().parents[2]
PARTICIPANT_SPEC = ROOT / "contracts" / "openapi" / "minduel-v1.yaml"
ADMIN_SPEC = ROOT / "contracts" / "openapi" / "minduel-admin-v1.yaml"
HTTP_METHODS = {"get", "post", "put", "patch", "delete"}


def enabled() -> bool:
    return os.environ.get("MINDUEL_LIVE_ACCEPTANCE") == "1"


def local_environment() -> dict[str, str]:
    values: dict[str, str] = {}
    for raw in (ROOT / ".env.local").read_text(encoding="utf-8").splitlines():
        if raw.strip() and not raw.lstrip().startswith("#") and "=" in raw:
            name, value = raw.split("=", 1)
            values[name] = value
    return values


def ssl_context() -> ssl.SSLContext:
    return ssl.create_default_context(cafile=ROOT / "build" / "local-tls" / "ca.crt")


def request_json(
    method: str,
    url: str,
    *,
    body: Any = None,
    headers: dict[str, str] | None = None,
) -> tuple[int, dict[str, str], Any]:
    request_headers = {"Accept": "application/json", "X-Correlation-Id": str(uuid.uuid4())}
    request_headers.update(headers or {})
    data = None
    if body is not None:
        data = json.dumps(body, separators=(",", ":")).encode("utf-8")
        request_headers["Content-Type"] = "application/json"
    request = urllib.request.Request(url, data=data, headers=request_headers, method=method.upper())
    opener = urllib.request.build_opener(
        urllib.request.ProxyHandler({}), urllib.request.HTTPSHandler(context=ssl_context())
    )
    try:
        response = opener.open(request, timeout=20)
    except urllib.error.HTTPError as error:
        response = error
    raw = response.read()
    response_headers = {key.lower(): value for key, value in response.headers.items()}
    if not raw:
        payload: Any = None
    elif "json" in response_headers.get("content-type", ""):
        payload = json.loads(raw.decode("utf-8"))
    else:
        payload = raw.decode("utf-8", errors="replace")
    return response.status, response_headers, payload


def _urlsafe(value: bytes) -> str:
    return base64.urlsafe_b64encode(value).rstrip(b"=").decode("ascii")


def participant_token(subject: str = "local-participant-1") -> str:
    values = local_environment()
    key = base64.b64decode(values["LOCAL_PROVIDER_KEY"])
    nonce = _urlsafe(os.urandom(18))
    expires = int(time.time()) + 240
    body = f"v1.{_urlsafe(subject.encode())}.{expires}.{_urlsafe(nonce.encode())}"
    assertion = body + "." + _urlsafe(hmac.new(key, body.encode("ascii"), hashlib.sha256).digest())
    status, _, payload = request_json(
        "POST",
        "https://api.minduel.local/v1/auth/provider",
        headers={"Idempotency-Key": "local-acceptance-" + uuid.uuid4().hex},
        body={
            "provider": "LOCAL",
            "assertion": assertion,
            "nonce": nonce,
            "deviceId": str(uuid.uuid5(uuid.NAMESPACE_DNS, "minduel-acceptance-" + subject)),
            "deviceName": "Local acceptance client",
            "language": "ar" if subject.endswith("2") else "en",
        },
    )
    if status != 200 or not isinstance(payload, dict) or not payload.get("accessToken"):
        raise AssertionError(f"local participant authentication failed: HTTP {status} {payload}")
    return str(payload["accessToken"])


def admin_token(role: str, *, step_up: bool = False) -> str:
    values = local_environment()
    key = base64.b64decode(values["ADMIN_LOCAL_PROVIDER_KEY"])
    issuer = "https://auth.minduel.local/admin"
    subject = "local-" + role.lower().replace("_", "-")
    assertion = _urlsafe(hmac.new(key, f"{issuer}\n{subject}".encode(), hashlib.sha256).digest())
    body = {"issuer": issuer, "subject": subject, "assertion": assertion}
    status, _, payload = request_json(
        "POST", "https://admin.minduel.local/admin/v1/auth/local", body=body
    )
    if status != 200 or not isinstance(payload, dict) or not payload.get("token"):
        raise AssertionError(f"local administrator authentication failed: HTTP {status} {payload}")
    token = str(payload["token"])
    if step_up:
        status, _, _ = request_json(
            "POST",
            "https://admin.minduel.local/admin/v1/auth/step-up",
            headers={"Authorization": f"Bearer {token}"},
            body=body,
        )
        if status != 200:
            raise AssertionError(f"administrator step-up failed: HTTP {status}")
    return token


def load_spec(path: Path) -> dict[str, Any]:
    return yaml.safe_load(path.read_text(encoding="utf-8"))


def resolve(spec: dict[str, Any], schema: dict[str, Any]) -> dict[str, Any]:
    while "$ref" in schema:
        node: Any = spec
        for part in schema["$ref"].removeprefix("#/").split("/"):
            node = node[part.replace("~1", "/").replace("~0", "~")]
        schema = node
    return schema


def example_value(spec: dict[str, Any], schema: dict[str, Any] | None, name: str = "value") -> Any:
    schema = resolve(spec, schema or {})
    if "example" in schema:
        return schema["example"]
    if "default" in schema:
        return schema["default"]
    if "const" in schema:
        return schema["const"]
    if schema.get("enum"):
        return schema["enum"][0]
    if "allOf" in schema:
        merged: dict[str, Any] = {}
        for branch in schema["allOf"]:
            value = example_value(spec, branch, name)
            if isinstance(value, dict):
                merged.update(value)
        return merged
    kind = schema.get("type")
    if isinstance(kind, list):
        kind = next((item for item in kind if item != "null"), "string")
    if kind == "object" or "properties" in schema:
        required = schema.get("required", [])
        return {
            field: example_value(spec, definition, field)
            for field, definition in schema.get("properties", {}).items()
            if field in required
        }
    if kind == "array":
        return [example_value(spec, schema.get("items", {}), name)] if schema.get("minItems", 0) else []
    if kind in {"integer", "number"}:
        return schema.get("minimum", 1)
    if kind == "boolean":
        return True
    if schema.get("format") == "uuid" or name.lower().endswith("id"):
        return "00000000-0000-4000-8000-000000000001"
    if schema.get("format") == "date-time":
        return "2026-01-01T00:00:00Z"
    if schema.get("format") == "email":
        return "local-acceptance@example.invalid"
    minimum = int(schema.get("minLength", 1))
    return ("local-acceptance-" + name)[: max(minimum, 64)].ljust(minimum, "x")


def operations(spec: dict[str, Any]) -> list[tuple[str, str, dict[str, Any], dict[str, Any]]]:
    result = []
    for path, path_item in spec["paths"].items():
        for method, operation in path_item.items():
            if method.lower() in HTTP_METHODS:
                result.append((method.upper(), path, path_item, operation))
    return result
