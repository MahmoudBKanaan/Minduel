#!/usr/bin/env python3
"""Reject production release configuration that enables unsafe or non-production behaviour."""
from __future__ import annotations
import argparse, importlib.util, json, re
from pathlib import Path
from urllib.parse import urlparse

HERE = Path(__file__).parent
SPEC = importlib.util.spec_from_file_location("config_validator", HERE.parent / "tools/config/validate_config.py")
CONFIG = importlib.util.module_from_spec(SPEC)
assert SPEC.loader
SPEC.loader.exec_module(CONFIG)

MANDATORY_TRUE = {
    "MINDUEL_SERVER_TLS", "MINDUEL_DATABASE_TLS", "MINDUEL_REDIS_TLS", "MINDUEL_MEDIA_TLS",
    "MINDUEL_SECURITY_TLS_REQUIRED", "MINDUEL_AUTH_ROTATE_REFRESH_ON_EVERY_REFRESH",
    "MINDUEL_FEATURE_REPORT_ENABLED", "MINDUEL_FEATURE_BLOCK_ENABLED",
    "MINDUEL_FEATURE_TERMS_ACCEPTANCE_ENABLED", "MINDUEL_FEATURE_ADULT_ELIGIBILITY_ENABLED",
}
MANDATORY_FALSE = {
    "MINDUEL_MEDIA_RECORDING_ENABLED", "MINDUEL_PUBLIC_REGISTRATION_ENABLED",
    "MINDUEL_LIVE_MATCHING_ENABLED",
}
DEFAULT_SECRET = re.compile(r"(?i)^(password|secret|changeme|changeit|admin|default|test|example)(?:123)?$")
NON_PRODUCTION_IDENTITY = re.compile(r"(?i)(?:^|[-_.])(debug|test|fake|demo|sample)(?:[-_.]|$)")


def verify(values: dict[str, str], schema: dict, path: Path, approved_regions: set[str]) -> list[str]:
    errors = CONFIG.validate(values, "production", path, schema)
    for name, value in values.items():
        lowered = name.lower()
        if ("debug" in lowered or "test_mode" in lowered) and value.lower() not in {"false", "0", "off"}:
            errors.append(f"debug/test flag enabled: {name}")
        if ("identity" in lowered or name == "MINDUEL_INSTANCE_ID") and NON_PRODUCTION_IDENTITY.search(value):
            errors.append(f"test identity in production: {name}")
        if schema.get("properties", {}).get(name, {}).get("x-secret") and DEFAULT_SECRET.fullmatch(value):
            errors.append(f"default secret in production: {name}")
        if value.startswith(("http://", "ws://")):
            errors.append(f"cleartext endpoint in production: {name}")
        parsed = urlparse(value)
        if parsed.hostname and (parsed.hostname in {"localhost", "127.0.0.1", "::1"} or parsed.hostname.endswith(".local")):
            errors.append(f"local endpoint in production: {name}")
    for name in sorted(MANDATORY_TRUE):
        if values.get(name) != "true":
            errors.append(f"mandatory production control disabled: {name}")
    for name in sorted(MANDATORY_FALSE):
        if values.get(name) != "false":
            errors.append(f"prohibited production control enabled: {name}")
    if values.get("MINDUEL_REGION") not in approved_regions:
        errors.append(f"unapproved production region: {values.get('MINDUEL_REGION')}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--file", type=Path, default=Path("config/environments/production.env.template"))
    parser.add_argument("--schema", type=Path, default=Path("config/application-config.schema.json"))
    parser.add_argument("--approved-region", action="append", default=["me-central2"])
    args = parser.parse_args()
    try:
        values, errors = CONFIG.read_environment(args.file)
        schema = json.loads(args.schema.read_text(encoding="utf-8"))
        errors.extend(verify(values, schema, args.file, set(args.approved_region)))
    except (OSError, ValueError, json.JSONDecodeError) as error:
        print(f"release configuration verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
