#!/usr/bin/env python3
"""Validate a Minduel environment template against the controlled configuration schema."""
from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[2]
SCHEMA = ROOT / "config/application-config.schema.json"
KEY = re.compile(r"^[A-Z][A-Z0-9_]+$")
SECRET_REFERENCE = re.compile(r"^\$\{(?:SECRET_MANAGER|KMS|RUNTIME_SECRET):[A-Za-z0-9_./-]+}$")


def read_environment(path: Path) -> tuple[dict[str, str], list[str]]:
    values: dict[str, str] = {}
    errors: list[str] = []
    for line_number, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            errors.append(f"{path}:{line_number}: expected NAME=VALUE")
            continue
        name, value = line.split("=", 1)
        if not KEY.fullmatch(name):
            errors.append(f"{path}:{line_number}: invalid variable name {name!r}")
        elif name in values:
            errors.append(f"{path}:{line_number}: duplicate variable {name}")
        else:
            values[name] = value
    return values, errors


def production_required(schema: dict) -> set[str]:
    for rule in schema.get("allOf", []):
        if rule.get("if", {}).get("properties", {}).get("SPRING_PROFILES_ACTIVE", {}).get("const") == "production":
            return set(rule["then"]["required"])
    raise ValueError("schema has no production requirement rule")


def validate(values: dict[str, str], environment: str, path: Path, schema: dict) -> list[str]:
    errors: list[str] = []
    definitions = schema["properties"]
    for name in sorted(set(values) - set(definitions)):
        errors.append(f"unknown variable: {name}")
    profile = values.get("SPRING_PROFILES_ACTIVE")
    if profile != environment:
        errors.append(f"SPRING_PROFILES_ACTIVE must equal {environment!r}")
    if environment == "production":
        for name in sorted(production_required(schema)):
            if not values.get(name):
                errors.append(f"missing production value: {name}")

    secret_file = path.name.endswith(".secrets.env")
    for name, value in values.items():
        definition = definitions.get(name)
        if definition is None:
            continue
        if definition.get("x-secret") and value and not secret_file and not SECRET_REFERENCE.fullmatch(value):
            errors.append(f"secret variable {name} has a literal value in non-secret file")
        is_external_secret_reference = bool(definition.get("x-secret") and SECRET_REFERENCE.fullmatch(value))
        if not is_external_secret_reference and len(value) < definition.get("minLength", 0):
            errors.append(f"{name} is shorter than its minimum length")
        if not is_external_secret_reference and len(value) > definition.get("maxLength", sys.maxsize):
            errors.append(f"{name} exceeds its maximum length")
        if "enum" in definition and value not in definition["enum"]:
            errors.append(f"{name} has disallowed value {value!r}")
        if pattern := definition.get("pattern"):
            if value and not is_external_secret_reference and re.search(pattern, value) is None:
                errors.append(f"{name} does not match its allowed pattern")
        if definition.get("format") == "uri" and value:
            parsed = urlparse(value)
            if parsed.scheme not in {"http", "https"} or not parsed.hostname or parsed.username or parsed.password:
                errors.append(f"{name} is not a safe absolute HTTP(S) URL")
            if environment in {"staging", "production"} and parsed.scheme != "https":
                errors.append(f"{name} must use HTTPS in {environment}")

    if environment in {"staging", "production"}:
        for name in ("MINDUEL_SERVER_TLS", "MINDUEL_DATABASE_TLS", "MINDUEL_REDIS_TLS", "MINDUEL_MEDIA_TLS", "MINDUEL_SECURITY_TLS_REQUIRED"):
            if values.get(name, definitions[name].get("default")) != "true":
                errors.append(f"unsafe flag: {name} must be true")
        for name in ("MINDUEL_SERVER_HOST", "MINDUEL_DATABASE_HOST", "MINDUEL_REDIS_HOST", "MINDUEL_MEDIA_HOST"):
            if values.get(name, "").lower() in {"localhost", "127.0.0.1", "::1"}:
                errors.append(f"unsafe production host: {name}")
    if values.get("MINDUEL_MEDIA_RECORDING_ENABLED", "false") != "false":
        errors.append("unsafe flag: recording must remain disabled")
    if values.get("MINDUEL_AUTH_ROTATE_REFRESH_ON_EVERY_REFRESH", "true") != "true":
        errors.append("unsafe flag: refresh rotation must remain enabled")
    if values.get("MINDUEL_NOTIFICATION_PROVIDER") == "fcm" and not values.get("MINDUEL_NOTIFICATION_CREDENTIALS"):
        errors.append("MINDUEL_NOTIFICATION_CREDENTIALS is required for FCM")
    return errors


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--environment", required=True, choices=("dev", "staging", "production"))
    parser.add_argument("--file", required=True, type=Path)
    parser.add_argument("--schema", type=Path, default=SCHEMA)
    args = parser.parse_args(argv)
    try:
        schema = json.loads(args.schema.read_text(encoding="utf-8"))
        values, errors = read_environment(args.file)
        errors.extend(validate(values, args.environment, args.file, schema))
    except (OSError, ValueError, json.JSONDecodeError) as exc:
        print(f"configuration validation failed: {exc}", file=sys.stderr)
        return 2
    for error in errors:
        print(error, file=sys.stderr)
    if errors:
        return 1
    print(f"valid {args.environment} configuration template: {args.file}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
