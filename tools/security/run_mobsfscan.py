#!/usr/bin/env python3
"""Run MobSFScan with its semantic scanner enabled on Windows.

libsast 3.1.6, pinned transitively by MobSFScan 0.4.5, returns ``None`` from
its Semgrep adapter on Windows. MobSFScan then crashes before reporting any
findings. This shim supplies the same JSON-producing Semgrep invocation on
Windows and otherwise delegates to MobSFScan unchanged.
"""

from __future__ import annotations

import json
import platform
import shutil
import subprocess


def _invoke_semgrep(paths, scan_rules):
    semgrep = shutil.which("semgrep.exe") or shutil.which("semgrep")
    if not semgrep:
        return {"results": [], "errors": ["Semgrep executable was not found."]}

    base_command = [
        semgrep,
        "--metrics=off",
        "--no-rewrite-rule-ids",
        "--json",
        "-q",
        "--config",
        scan_rules,
    ]
    batches: list[list[str]] = []
    batch: list[str] = []
    command_length = sum(len(part) + 3 for part in base_command)
    for path in (item.as_posix() for item in paths):
        if batch and command_length + len(path) + 3 > 24_000:
            batches.append(batch)
            batch = []
            command_length = sum(len(part) + 3 for part in base_command)
        batch.append(path)
        command_length += len(path) + 3
    if batch:
        batches.append(batch)

    merged = {"results": [], "errors": []}
    for targets in batches:
        completed = subprocess.run(
            [*base_command, *targets], capture_output=True, text=True, check=False
        )
        try:
            output = json.loads(completed.stdout)
        except json.JSONDecodeError:
            detail = completed.stderr.strip() or completed.stdout.strip()
            merged["errors"].append(detail or "Semgrep produced no JSON output.")
            continue
        merged["results"].extend(output.get("results", []))
        merged["errors"].extend(output.get("errors", []))
    return merged


def main() -> None:
    if platform.system() == "Windows":
        import libsast.core_sgrep.semantic_sgrep as semantic_sgrep

        semantic_sgrep.invoke_semgrep = _invoke_semgrep

    from mobsfscan.__main__ import main as mobsfscan_main

    mobsfscan_main()


if __name__ == "__main__":
    main()
