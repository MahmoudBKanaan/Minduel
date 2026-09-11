"""Contract-driven requests against every operation on the running local backend."""
from __future__ import annotations

import json
import urllib.parse
import uuid
from typing import Any

import pytest

from .live_support import (
    ADMIN_SPEC,
    PARTICIPANT_SPEC,
    admin_token,
    enabled,
    example_value,
    load_spec,
    operations,
    participant_token,
    request_json,
    resolve,
)


pytestmark = pytest.mark.skipif(not enabled(), reason="run through scripts/local_acceptance.py")
PARTICIPANT = load_spec(PARTICIPANT_SPEC)
ADMIN = load_spec(ADMIN_SPEC)
PARTICIPANT_CASES = sorted(
    operations(PARTICIPANT),
    key=lambda case: ("Deletion" in case[3].get("operationId", ""), case[3].get("operationId", "")),
)


def _case_id(case: tuple[str, str, dict[str, Any], dict[str, Any]]) -> str:
    return case[3].get("operationId", case[0] + case[1])


def _request(
    spec: dict[str, Any],
    base: str,
    case: tuple[str, str, dict[str, Any], dict[str, Any]],
    token: str | None,
) -> tuple[int, dict[str, str], Any]:
    method, path, path_item, operation = case
    headers = {"Idempotency-Key": "live-contract-" + uuid.uuid4().hex}
    if token:
        headers["Authorization"] = "Bearer " + token
    query: list[tuple[str, str]] = []
    parameters = list(path_item.get("parameters", [])) + list(operation.get("parameters", []))
    for unresolved in parameters:
        parameter = resolve(spec, unresolved)
        value = str(example_value(spec, parameter.get("schema", {}), parameter["name"]))
        if parameter["in"] == "path":
            path = path.replace("{" + parameter["name"] + "}", urllib.parse.quote(value, safe=""))
        elif parameter["in"] == "header" and parameter.get("required"):
            headers[parameter["name"]] = "local acceptance contract"
        elif parameter["in"] == "query" and parameter.get("required"):
            query.append((parameter["name"], value))
    body = None
    request_body = operation.get("requestBody")
    if request_body:
        request_body = resolve(spec, request_body)
        content = request_body.get("content", {})
        media = content.get("application/json") or next(iter(content.values()), {})
        body = example_value(spec, media.get("schema", {}), "request")
    url = base + path + (("?" + urllib.parse.urlencode(query)) if query else "")
    return request_json(method, url, body=body, headers=headers)


def _assert_documented(operation: dict[str, Any], result: tuple[int, dict[str, str], Any]) -> None:
    status, headers, payload = result
    documented = {int(code) for code in operation["responses"] if str(code).isdigit()}
    assert status in documented, (
        f"{operation.get('operationId')} returned undocumented HTTP {status}; "
        f"declared={sorted(documented)} payload={json.dumps(payload, ensure_ascii=False)[:500]}"
    )
    assert status < 500, f"{operation.get('operationId')} reached a failing local runtime path"
    if payload is not None:
        assert "json" in headers.get("content-type", ""), operation.get("operationId")


@pytest.mark.parametrize("case", PARTICIPANT_CASES, ids=_case_id)
def test_every_participant_operation_reaches_a_documented_live_runtime_path(case) -> None:
    operation = case[3]
    # A separate real session prevents logout/session-revocation operations from turning all
    # later cases into superficial 401 checks.
    token = None if operation.get("security") == [] else participant_token()
    _assert_documented(operation, _request(PARTICIPANT, "https://api.minduel.local", case, token))


@pytest.mark.parametrize("case", operations(ADMIN), ids=_case_id)
def test_every_admin_operation_reaches_a_documented_authorized_live_runtime_path(case) -> None:
    operation = case[3]
    if operation.get("security") == []:
        # The actual authentication endpoint is exercised by admin_token; a second malformed
        # login here proves its documented negative contract without creating fixture auth.
        result = _request(ADMIN, "https://admin.minduel.local/admin/v1", case, None)
    else:
        roles = operation.get("x-admin-roles") or ["SYSTEM_ADMINISTRATOR"]
        token = admin_token(roles[0], step_up=bool(operation.get("x-step-up-required")))
        result = _request(ADMIN, "https://admin.minduel.local/admin/v1", case, token)
    _assert_documented(operation, result)
