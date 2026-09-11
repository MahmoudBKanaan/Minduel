#!/usr/bin/env python3
"""Validate sequential construction instructions and one reviewed completion per task."""
from __future__ import annotations
import argparse, json, re
from datetime import datetime
from pathlib import Path

TASK = re.compile(r"(?ms)^[ \t]*(\d+)\.[ \t]+(.*?)(?=^[ \t]*\d+\.[ \t]+|\Z)")
SHA = re.compile(r"^[0-9a-f]{40}$")
REQUIRED = {"taskNumber", "commit", "pullRequest", "executor", "startedAt", "endedAt",
            "result", "filesChanged", "testsRun", "evidence", "reviewer"}


def parse_manual(path: Path) -> dict[int, str]:
    matches = [(int(number), text.strip()) for number, text in TASK.findall(path.read_text(encoding="utf-8"))]
    if not matches:
        raise ValueError("construction manual contains no numbered instructions")
    numbers = [number for number, _ in matches]
    expected = list(range(1, numbers[-1] + 1))
    if numbers != expected:
        raise ValueError("construction instruction numbering is duplicated, unordered, or non-sequential")
    return dict(matches)


def load_records(path: Path) -> dict[int, dict]:
    records = {}
    for line_number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if not line.strip():
            continue
        record = json.loads(line)
        missing = REQUIRED - record.keys()
        if missing:
            raise ValueError(f"completion line {line_number} lacks: {', '.join(sorted(missing))}")
        number = record["taskNumber"]
        if number in records:
            raise ValueError(f"duplicate completion record: {number}")
        if not isinstance(number, int) or not SHA.fullmatch(record["commit"]):
            raise ValueError(f"invalid task number or commit on line {line_number}")
        start = datetime.fromisoformat(record["startedAt"].replace("Z", "+00:00"))
        end = datetime.fromisoformat(record["endedAt"].replace("Z", "+00:00"))
        if start.tzinfo is None or end.tzinfo is None or end < start:
            raise ValueError(f"invalid completion interval on line {line_number}")
        if record["result"] not in {"PASS", "NOT_APPLICABLE"}:
            raise ValueError(f"invalid completion result on line {line_number}")
        if record["result"] == "NOT_APPLICABLE" and not record.get("notApplicable", {}).get("approvedBy"):
            raise ValueError(f"not-applicable task lacks approval on line {line_number}")
        for field in ("executor", "reviewer"):
            if not isinstance(record[field], str) or not record[field].strip():
                raise ValueError(f"completion line {line_number} lacks {field}")
        for field in ("filesChanged", "testsRun", "evidence"):
            if not isinstance(record[field], list) or (field == "evidence" and not record[field]):
                raise ValueError(f"completion line {line_number} has invalid {field}")
        records[number] = record
    return records


def verify(manual: Path, completion: Path) -> list[str]:
    tasks, records = parse_manual(manual), load_records(completion)
    errors = [f"missing completion record: {number}" for number in tasks if number not in records]
    errors += [f"completion has no instruction: {number}" for number in records if number not in tasks]
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manual", type=Path, required=True)
    parser.add_argument("--completion", type=Path, default=Path("docs/construction/completion.jsonl"))
    args = parser.parse_args()
    try:
        errors = verify(args.manual, args.completion)
    except (OSError, ValueError, json.JSONDecodeError) as error:
        print(f"manual completion verification failed: {error}")
        return 1
    for error in errors:
        print(f"ERROR: {error}")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
