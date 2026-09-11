#!/usr/bin/env python3
"""Stream component-filtered local Compose logs with fail-closed secret redaction."""
from __future__ import annotations

import argparse
import re
import subprocess
import sys

import local_stack


SAFE_DURATION = re.compile(r"^(?:\d+[smhd]|\d{4}-\d{2}-\d{2}T[^\s]+)$")
SAFE_COMPONENT = re.compile(r"^[a-z0-9][a-z0-9-]*$")


def redact(text: str, values: dict[str, str]) -> str:
    redacted = text
    for name, value in values.items():
        if name in local_stack.REQUIRED_ENVIRONMENT and value:
            redacted = redacted.replace(value, f"[REDACTED_{name}]")
    patterns = (
        (r"(?i)(authorization\s*[:=]\s*bearer\s+)[^\s,;]+", r"\1[REDACTED_TOKEN]"),
        (r"(?i)((?:password|secret|token|api[_-]?key)\s*[:=]\s*)[^\s,;]+", r"\1[REDACTED]"),
        (r"\beyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\b", "[REDACTED_JWT]"),
    )
    for pattern, replacement in patterns:
        redacted = re.sub(pattern, replacement, redacted)
    return redacted


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("component", nargs="?", default="all", help="Compose service name, or 'all'")
    parser.add_argument("--since", default="10m", help="Docker duration such as 10m, 1h or an RFC3339 timestamp")
    parser.add_argument("--tail", type=int, default=500)
    parser.add_argument("--follow", action="store_true")
    args = parser.parse_args(argv)
    if args.component != "all" and (not SAFE_COMPONENT.fullmatch(args.component) or args.component not in local_stack.ALL_SERVICES):
        parser.error(f"component must be 'all' or one of: {', '.join(sorted(local_stack.ALL_SERVICES))}")
    if not SAFE_DURATION.fullmatch(args.since):
        parser.error("--since must be a Docker duration (10m, 1h, 1d) or RFC3339 timestamp")
    if args.tail < 1 or args.tail > 100000:
        parser.error("--tail must be between 1 and 100000")
    try:
        values = local_stack.environment()
        command = local_stack.compose_command(
            values["MINDUEL_NETWORK_PROFILE"], "logs", "--no-color", "--since", args.since,
            "--tail", str(args.tail), *(["--follow"] if args.follow else []),
            *([] if args.component == "all" else [args.component]),
        )
        process = subprocess.Popen(
            command, cwd=local_stack.ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            text=True, encoding="utf-8", errors="replace",
        )
        assert process.stdout is not None
        for line in process.stdout:
            print(redact(line.rstrip("\r\n"), values), flush=True)
        return process.wait()
    except (OSError, RuntimeError) as error:
        print(f"ERROR: cannot read local logs: {error}", file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        return 130


if __name__ == "__main__":
    raise SystemExit(main())
