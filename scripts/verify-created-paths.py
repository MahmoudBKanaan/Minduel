#!/usr/bin/env python3
"""Require repository paths named by completed construction instructions to exist."""
from __future__ import annotations
import argparse, re
from pathlib import Path

from importlib.util import module_from_spec, spec_from_file_location

HERE = Path(__file__).parent
SPEC = spec_from_file_location("manual_completion", HERE / "verify-manual-completion.py")
MANUAL = module_from_spec(SPEC)
assert SPEC.loader
SPEC.loader.exec_module(MANUAL)
BACKTICK = re.compile(r"`([^`\r\n]+)`")


def named_paths(instruction: str) -> list[str]:
    result = []
    for value in BACKTICK.findall(instruction):
        value = value.strip().replace("\\", "/")
        if value.startswith(("/", "~")) or ".." in Path(value).parts:
            continue
        if "/" in value or re.search(r"\.[A-Za-z0-9]{1,8}$", value):
            result.append(value)
    return result


def verify(root: Path, manual: Path, completion: Path) -> list[str]:
    tasks = MANUAL.parse_manual(manual)
    records = MANUAL.load_records(completion)
    errors = []
    for number, instruction in tasks.items():
        record = records.get(number)
        if not record:
            continue
        paths = named_paths(instruction)
        if record["result"] == "NOT_APPLICABLE":
            approval = record.get("notApplicable", {})
            if paths and (not approval.get("reason") or not approval.get("approvedBy")):
                errors.append(f"task {number} has unapproved not-applicable paths")
            continue
        for relative in paths:
            candidate = (root / relative).resolve()
            if root.resolve() not in candidate.parents and candidate != root.resolve():
                errors.append(f"task {number} path escapes repository: {relative}")
            elif not candidate.exists():
                errors.append(f"task {number} completed path is missing: {relative}")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--manual", type=Path, required=True)
    parser.add_argument("--completion", type=Path, default=Path("docs/construction/completion.jsonl"))
    args = parser.parse_args()
    try:
        errors = verify(args.root.resolve(), args.manual, args.completion)
    except (OSError, ValueError) as error:
        print(f"created-path verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
