#!/usr/bin/env python3
"""Compare REST/WebSocket contracts with handlers, generated clients, and contract tests."""
from __future__ import annotations
import argparse, hashlib, json, re
from pathlib import Path

import yaml

HTTP_METHODS = {"get", "post", "put", "patch", "delete"}


def lower_camel(value: str) -> str:
    return value[:1].lower() + value[1:]


def openapi_operations(path: Path) -> list[tuple[str, str, str]]:
    document = yaml.safe_load(path.read_text(encoding="utf-8"))
    operations = []
    for route, item in document.get("paths", {}).items():
        for method, operation in item.items():
            if method in HTTP_METHODS and isinstance(operation, dict):
                operation_id = operation.get("operationId")
                if not operation_id:
                    raise ValueError(f"operationId missing: {method.upper()} {route}")
                operations.append((method, route, operation_id))
    return operations


def verify(root: Path) -> list[str]:
    errors = []
    contract = root / "contracts/openapi/minduel-v1.yaml"
    contract_hash = hashlib.sha256(contract.read_bytes()).hexdigest()
    backend_main = "\n".join(
        path.read_text(encoding="utf-8", errors="replace")
        for path in (root / "backend").glob("*/src/main/java/**/*.java")
    )
    for method, route, operation_id in openapi_operations(contract):
        function = lower_camel(operation_id)
        if not re.search(rf"\b{re.escape(function)}\s*\(", backend_main):
            errors.append(f"backend handler missing: {method.upper()} {route} ({operation_id})")
        android = root / f"android/core-network/src/main/kotlin/com/minduel/api/generated/{operation_id}Api.kt"
        admin = root / f"admin-web/src/api/generated/{function}.ts"
        for client in (android, admin):
            if not client.is_file():
                errors.append(f"generated client missing: {client.relative_to(root)}")
            else:
                content = client.read_text(encoding="utf-8")
                if "@generated" not in content or f"Contract-SHA256: {contract_hash}" not in content:
                    errors.append(f"generated client drift: {client.relative_to(root)}")
        tests = list((root / "backend").glob(f"*/src/test/java/**/*{operation_id}ApiTest.java"))
        if not tests:
            errors.append(f"REST contract test missing: {operation_id}")

    gateway = (root / "backend/battle/src/main/java/com/minduel/battle/api/ws/WebSocketGateway.java").read_text(
        encoding="utf-8"
    )
    mapper = (root / "backend/battle/src/main/java/com/minduel/battle/api/ws/command/WebSocketCommandObjectMapper.java").read_text(
        encoding="utf-8"
    )
    websocket_test = (root / "tests/contracts/test_websocket_contracts.py").read_text(encoding="utf-8")
    for schema in sorted((root / "contracts/websocket/commands").glob("*.schema.json")):
        document = json.loads(schema.read_text(encoding="utf-8"))
        command_type = document["allOf"][1]["properties"]["type"]["const"]
        stem = "".join(part.title() for part in schema.stem.replace(".schema", "").split("-"))
        if f'case "{command_type}"' not in gateway:
            errors.append(f"WebSocket command handler missing: {command_type}")
        if f"read{stem}TextFrame" not in mapper:
            errors.append(f"WebSocket command mapper missing: {command_type}")
    for directory in ("commands", "events"):
        for schema in (root / f"contracts/websocket/{directory}").glob("*.schema.json"):
            example = root / f"contracts/websocket/examples/{schema.name.replace('.schema', '')}"
            if not example.is_file():
                errors.append(f"WebSocket example missing: {schema.relative_to(root)}")
    if "commands" not in websocket_test or "events" not in websocket_test:
        errors.append("WebSocket contract tests do not cover commands and events")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    args = parser.parse_args()
    try:
        errors = verify(args.root.resolve())
    except (OSError, ValueError, KeyError, json.JSONDecodeError, yaml.YAMLError) as error:
        print(f"contract implementation verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
