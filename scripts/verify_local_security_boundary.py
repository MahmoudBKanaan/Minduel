#!/usr/bin/env python3
"""Fail a source build if a reviewed local-only relaxation leaks into non-local configuration."""
from __future__ import annotations

from pathlib import Path
import sys


ROOT = Path(__file__).resolve().parents[1]


def require(source: str, needle: str, failures: list[str], label: str) -> None:
    if needle not in source:
        failures.append(f"{label}: missing {needle!r}")


def main() -> int:
    failures: list[str] = []
    application = (ROOT / "android/app/build.gradle.kts").read_text(encoding="utf-8")
    manifest = (ROOT / "android/app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
    compose = (ROOT / "infrastructure/compose/compose.yaml").read_text(encoding="utf-8")
    guard = (ROOT / "backend/application/src/main/java/com/minduel/config/LocalOnlySecurityGuard.java").read_text(encoding="utf-8")
    require(application, 'getByName("release")', failures, "Android release")
    for invariant in (
        'buildConfigField("boolean", "ALLOW_LOCAL_CLEARTEXT", "false")',
        'buildConfigField("boolean", "ENABLE_NETWORK_LOGGING", "false")',
        'buildConfigField("boolean", "ENABLE_LOCAL_IDENTITY_PROVIDER", "false")',
        'buildConfigField("String", "LOCAL_TOPOLOGY", "\\"REMOTE\\"")',
    ):
        require(application, invariant, failures, "Android release")
    require(manifest, 'android:usesCleartextTraffic="false"', failures, "Android manifest")
    require(compose, "SPRING_PROFILES_ACTIVE: local", failures, "Local Compose isolation")
    require(guard, 'profiles.contains("local")', failures, "Backend local-only guard")
    require(guard, "local-provider-enabled", failures, "Backend local-only guard")
    for profile in ("production", "staging", "dev"):
        source = (ROOT / f"backend/application/src/main/resources/application-{profile}.yaml").read_text(encoding="utf-8")
        lowered = source.lower()
        if "local-provider-enabled: true" in lowered or "synthetic-local" in lowered or ".minduel.local" in lowered:
            failures.append(f"backend {profile}: contains a local-only provider, secret, or hostname")
        require(source, "tls: true", failures, f"backend {profile}")
        require(source, "tls-required: true", failures, f"backend {profile}")
    if failures:
        print("Local security boundary verification failed:", file=sys.stderr)
        for failure in failures:
            print(f"- {failure}", file=sys.stderr)
        return 1
    print("Local-only security relaxations are confined to local/test source sets and profiles.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
