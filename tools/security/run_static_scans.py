#!/usr/bin/env python3
"""Execute the pinned static scan plan and retain release-scoped invocation evidence."""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
from datetime import datetime, timezone
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[2]
SAFE_RELEASE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$")


def commands(plan: dict, evidence: Path, images: dict[str, str]) -> list[tuple[str, list[str]]]:
    result = []
    for scan in plan["scans"]:
        template = scan["command"]
        if scan["id"] != "container":
            result.append((scan["id"], [part.replace("{evidence}", str(evidence)) for part in template]))
            continue
        if set(images) != {"backend", "admin-web", "livekit", "coturn"}:
            raise ValueError("all four immutable container image digests are required")
        for artifact, digest in sorted(images.items()):
            if not digest.startswith("sha256:") or len(digest) != 71:
                raise ValueError(f"invalid immutable image digest for {artifact}")
            result.append((f"container-{artifact}", [part.replace("{evidence}", str(evidence))
                .replace("{artifact}", artifact).replace("{immutableImageDigest}", digest) for part in template]))
    return result


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--release-id", required=True)
    parser.add_argument("--image", action="append", default=[], metavar="NAME=SHA256")
    args = parser.parse_args()
    if not SAFE_RELEASE.fullmatch(args.release_id):
        raise SystemExit("invalid release ID")
    images = dict(item.split("=", 1) for item in args.image)
    plan_path = ROOT / "config/security/static-scan-plan.yaml"
    plan = yaml.safe_load(plan_path.read_text(encoding="utf-8"))
    evidence = ROOT / "build/evidence" / args.release_id / "security/static"
    evidence.mkdir(parents=True, exist_ok=False)
    invocations = []
    for scan_id, command in commands(plan, evidence, images):
        started = datetime.now(timezone.utc).isoformat()
        # Commands come exclusively from the version-controlled scan plan; CLI values only replace
        # validated digest/release placeholders and are passed as an argv list without a shell.
        completed = subprocess.run(command, cwd=ROOT, check=False)  # nosemgrep
        invocations.append({"scanId": scan_id, "command": command, "startedAtUtc": started,
                            "exitCode": completed.returncode})
        if completed.returncode != 0:
            break
    (evidence / "invocation.json").write_text(
        json.dumps({"releaseId": args.release_id, "plan": str(plan_path.relative_to(ROOT)),
                    "ci": os.environ.get("CI") == "true", "invocations": invocations}, indent=2) + "\n",
        encoding="utf-8",
    )
    return 0 if len(invocations) == len(commands(plan, evidence, images)) and all(
        item["exitCode"] == 0 for item in invocations) else 1


if __name__ == "__main__":
    raise SystemExit(main())
