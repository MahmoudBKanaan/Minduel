import importlib.util
import json
from pathlib import Path

import pytest


HERE = Path(__file__).parent


def load(filename: str):
    spec = importlib.util.spec_from_file_location(filename.replace("-", "_"), HERE / filename)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader
    spec.loader.exec_module(module)
    return module


COMPLETION = load("verify-manual-completion.py")
PATHS = load("verify-created-paths.py")


def record(number: int, result: str = "PASS") -> dict:
    value = {
        "taskNumber": number, "commit": "a" * 40, "pullRequest": 123,
        "executor": "builder", "startedAt": "2026-07-26T10:00:00Z",
        "endedAt": "2026-07-26T10:30:00Z", "result": result,
        "filesChanged": ["created/file.txt"], "testsRun": ["unit"],
        "evidence": ["evidence/task.json"], "reviewer": "reviewer",
    }
    if result == "NOT_APPLICABLE":
        value["notApplicable"] = {"reason": "platform does not apply", "approvedBy": "owner"}
    return value


def write_records(path: Path, *records: dict) -> None:
    path.write_text("".join(json.dumps(item) + "\n" for item in records), encoding="utf-8")


def test_manual_requires_sequential_unique_numbering_and_every_completion(tmp_path: Path):
    manual, completion = tmp_path / "manual.md", tmp_path / "completion.jsonl"
    manual.write_text("1. Create `created/file.txt`\n2. Review it\n", encoding="utf-8")
    write_records(completion, record(1), record(2))
    assert COMPLETION.verify(manual, completion) == []
    manual.write_text("1. First\n3. Third\n", encoding="utf-8")
    with pytest.raises(ValueError, match="non-sequential"):
        COMPLETION.parse_manual(manual)


def test_manual_rejects_missing_and_duplicate_records(tmp_path: Path):
    manual, completion = tmp_path / "manual.md", tmp_path / "completion.jsonl"
    manual.write_text("1. First\n2. Second\n", encoding="utf-8")
    write_records(completion, record(1))
    assert COMPLETION.verify(manual, completion) == ["missing completion record: 2"]
    completion.write_text(completion.read_text(encoding="utf-8") * 2, encoding="utf-8")
    with pytest.raises(ValueError, match="duplicate"):
        COMPLETION.load_records(completion)


def test_created_paths_must_exist_or_have_approved_not_applicable(tmp_path: Path):
    manual, completion = tmp_path / "manual.md", tmp_path / "completion.jsonl"
    manual.write_text("1. Create `created/file.txt`\n", encoding="utf-8")
    write_records(completion, record(1))
    assert PATHS.verify(tmp_path, manual, completion) == [
        "task 1 completed path is missing: created/file.txt"
    ]
    (tmp_path / "created").mkdir()
    (tmp_path / "created/file.txt").write_text("done", encoding="utf-8")
    assert PATHS.verify(tmp_path, manual, completion) == []
    write_records(completion, record(1, "NOT_APPLICABLE"))
    assert PATHS.verify(tmp_path, manual, completion) == []
