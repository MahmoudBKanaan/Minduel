#!/usr/bin/env python3
"""Reject runtime AI/ASR answer-scoring, answer recording, and related dependencies."""
from __future__ import annotations

import argparse
import re
from pathlib import Path

EXCLUDED = {
    ".git", ".github", ".gradle", ".openai", "build", "dist", "docs",
    "node_modules", "scripts", "tests", "tools",
}
TEXT_SUFFIXES = {
    ".gradle", ".java", ".json", ".kt", ".kts", ".properties", ".sql",
    ".tf", ".toml", ".ts", ".tsx", ".xml", ".yaml", ".yml",
}
RULES = {
    "ai-scoring-dependency": re.compile(
        r"\b(openai|anthropic|whisper|deepgram|assemblyai|google-cloud-speech|amazon-transcribe)\b",
        re.IGNORECASE,
    ),
    "ai-asr-scoring-module": re.compile(
        r"\b(ai|asr|transcription)[_-]?(answer)?[_-]?(score|scoring|grader|grading)"
        r"(?:[_-]?(module|service|worker|adapter))?\b",
        re.IGNORECASE,
    ),
    "ai-asr-scoring-route": re.compile(
        r"/(?:ai|asr|transcri(?:be|ption))/(?:answer-?)?(?:score|grade)|/(?:answer-?)?(?:score|grade)/(?:ai|asr)",
        re.IGNORECASE,
    ),
    "ai-asr-scoring-event": re.compile(
        r"\b(?:AI|ASR|TRANSCRIPT)(?:_ANSWER)?_(?:SCORED|GRADED)\b|\bANSWER_(?:TRANSCRIBED|RECORDED|UPLOADED)\b"
    ),
    "answer-media-storage": re.compile(
        r"\b(answer|battle)[_-]?(audio|recording|transcript)[_-]?(bucket|blob|object|table|repository|store|storage)\b",
        re.IGNORECASE,
    ),
    "unsafe-recording-config": re.compile(
        r"(?:recording|egress|transcription)[._-]?(?:enabled)?\s*[:=]\s*[\"']?true\b",
        re.IGNORECASE,
    ),
}


def candidates(root: Path):
    for path in root.rglob("*"):
        if not path.is_file() or path.suffix.lower() not in TEXT_SUFFIXES:
            continue
        relative = path.relative_to(root)
        if any(part in EXCLUDED for part in relative.parts):
            continue
        if any(relative.parts[index:index + 2] in (("src", "test"), ("src", "androidTest"))
               for index in range(len(relative.parts) - 1)):
            continue
        yield path, relative.as_posix()


def scan(root: Path) -> list[str]:
    findings = []
    for path, relative in candidates(root.resolve()):
        searchable = relative + "\n" + path.read_text(encoding="utf-8", errors="replace")
        for rule, pattern in RULES.items():
            match = pattern.search(searchable)
            if match:
                line = searchable[:match.start()].count("\n")
                findings.append(f"{rule}: {relative}:{max(1, line)}")
    return findings


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root", nargs="?", type=Path, default=Path("."))
    args = parser.parse_args()
    findings = scan(args.root)
    for finding in findings:
        print(f"PROHIBITED: {finding}")
    return 1 if findings else 0


if __name__ == "__main__":
    raise SystemExit(main())
