#!/usr/bin/env python3
"""Prepare a workstation for the complete Minduel local stack."""
from __future__ import annotations

import argparse
import os
import subprocess
import sys
from pathlib import Path

from create_local_env import generate as generate_local_environment


ROOT = Path(__file__).resolve().parents[1]
HOSTS = (
    "api.minduel.local", "admin.minduel.local", "livekit.minduel.local",
    "turn.minduel.local", "grafana.minduel.local",
)


def run(*command: str, cwd: Path = ROOT) -> None:
    print(f"+ [{cwd}] {' '.join(command)}", flush=True)
    subprocess.run(command, cwd=cwd, check=True)


def configure_hosts(address: str) -> None:
    if os.name == "nt":
        run(
            "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File",
            str(ROOT / "scripts" / "configure-local-hosts.ps1"), "-Address", address,
        )
        return
    hosts_path = Path("/etc/hosts")
    if not os.access(hosts_path, os.W_OK):
        raise RuntimeError("write access to /etc/hosts is required; rerun local-bootstrap with sudo")
    begin, end = "# BEGIN MINDUEL LOCAL", "# END MINDUEL LOCAL"
    lines = hosts_path.read_text(encoding="utf-8").splitlines()
    output: list[str] = []
    skipping = False
    for line in lines:
        if line == begin:
            skipping = True
            continue
        if line == end:
            skipping = False
            continue
        if not skipping:
            output.append(line)
    output.extend((begin, *(f"{address}\t{name}" for name in HOSTS), end))
    hosts_path.write_text("\n".join(output) + "\n", encoding="utf-8")


def trust_ca() -> None:
    if os.name == "nt":
        run(
            "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File",
            str(ROOT / "scripts" / "trust-local-ca.ps1"),
        )
        return
    certificate = ROOT / "build" / "local-tls" / "ca.crt"
    if sys.platform == "darwin":
        run("security", "add-trusted-cert", "-d", "-r", "trustRoot", "-k", str(Path.home() / "Library/Keychains/login.keychain-db"), str(certificate))
        return
    destination = Path("/usr/local/share/ca-certificates/minduel-local-ca.crt")
    if not os.access(destination.parent, os.W_OK):
        raise RuntimeError("CA trust-store write access is required; rerun local-bootstrap with sudo")
    destination.write_bytes(certificate.read_bytes())
    run("update-ca-certificates")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--profile", choices=("emulator", "lan"), default="emulator")
    parser.add_argument("--lan-ip", default="127.0.0.1")
    parser.add_argument("--skip-host-configuration", action="store_true", help="CI-only: do not edit the host resolver or trust store")
    args = parser.parse_args(argv)
    try:
        run(sys.executable, str(ROOT / "scripts" / "bootstrap.py"))
        environment = generate_local_environment(profile=args.profile, lan_ip=args.lan_ip)
        print(f"Created or verified ignored local secrets: {environment}")
        run(sys.executable, str(ROOT / "scripts" / "create-local-tls.py"))
        if not args.skip_host_configuration:
            address = "127.0.0.1" if args.profile == "emulator" else args.lan_ip
            configure_hosts(address)
            trust_ca()
        run(sys.executable, str(ROOT / "scripts" / "bootstrap_python.py"))
        run("pnpm", "install", "--frozen-lockfile", cwd=ROOT / "admin-web")
        run("pnpm", "exec", "playwright", "install", "chromium", cwd=ROOT / "admin-web")
        maven = "mvnw.cmd" if os.name == "nt" else "./mvnw"
        gradle = "gradlew.bat" if os.name == "nt" else "./gradlew"
        run(str(ROOT / "backend" / maven), "--batch-mode", "--no-transfer-progress", "-DskipTests", "dependency:go-offline", cwd=ROOT / "backend")
        run(str(ROOT / "android" / gradle), "--no-daemon", "dependencies", cwd=ROOT / "android")
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        print(f"ERROR: local bootstrap failed: {error}", file=sys.stderr)
        return 1
    print("Minduel local bootstrap complete.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
