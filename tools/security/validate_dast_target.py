#!/usr/bin/env python3
"""Validate a DAST target attestation before any active request is sent."""
from __future__ import annotations

import argparse
import ipaddress
import json
import socket
from pathlib import Path
from urllib.parse import urlsplit


def validate_target(target: str, allowed_hosts: set[str], environment: str, resolver=socket.getaddrinfo) -> dict:
    parsed = urlsplit(target)
    host = (parsed.hostname or "").lower().rstrip(".")
    if parsed.scheme != "https" or parsed.username or parsed.password or parsed.fragment:
        raise ValueError("DAST target must be an absolute credential-free HTTPS URL")
    if environment.upper() != "STAGING" or not host or host not in {h.lower().rstrip('.') for h in allowed_hosts}:
        raise ValueError("DAST target is not an explicitly approved staging host")
    if any(label in host for label in ("prod", "production")):
        raise ValueError("Production-like hostname marker is forbidden for DAST")
    addresses = {row[4][0] for row in resolver(host, parsed.port or 443, type=socket.SOCK_STREAM)}
    if not addresses:
        raise ValueError("DAST target did not resolve")
    for value in addresses:
        address = ipaddress.ip_address(value)
        if address.is_private or address.is_loopback or address.is_link_local or address.is_multicast:
            raise ValueError("DAST target resolved to a non-public address")
    return {"environment": "STAGING", "scheme": "https", "host": host, "addresses": sorted(addresses)}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--target", required=True)
    parser.add_argument("--allowed-host", action="append", required=True)
    parser.add_argument("--environment", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = validate_target(args.target, set(args.allowed_host), args.environment)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
