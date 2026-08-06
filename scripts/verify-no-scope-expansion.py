#!/usr/bin/env python3
"""Reject unapproved capabilities that expand Minduel Version 1 product scope."""
from __future__ import annotations

import argparse
import re
from pathlib import Path

EXCLUDED = {".git", ".gradle", ".openai", "build", "dist", "docs", "node_modules", "scripts", "tests", "tools"}
TEXT_SUFFIXES = {
    ".gradle", ".java", ".json", ".kt", ".kts", ".properties", ".sql",
    ".tf", ".toml", ".ts", ".tsx", ".xml", ".yaml", ".yml",
}
RULES = {
    "video": re.compile(r"\b(?:video[_-]?(?:call|track|room|capture)|enable[_-]?video)\b", re.IGNORECASE),
    "group-room": re.compile(r"\b(?:group[_-]?room|multi[_-]?party[_-]?room)\b", re.IGNORECASE),
    "direct-message": re.compile(r"\b(?:direct[_-]?messag(?:e|ing)|private[_-]?chat)\b", re.IGNORECASE),
    "public-feed": re.compile(r"\b(?:public[_-]?feed|activity[_-]?feed)\b", re.IGNORECASE),
    "minor-account": re.compile(r"\b(?:minor[_-]?account|child[_-]?account|under[_-]?18[_-]?(?:account|signup))\b", re.IGNORECASE),
    "cash-wagering": re.compile(r"\b(?:cash[_-]?wager|cash[_-]?bet|real[_-]?money[_-]?(?:stake|wager))\b", re.IGNORECASE),
    "gender-matching": re.compile(r"\b(?:gender|sex)[_-]?(?:match|matching|weight|preference|filter)\b", re.IGNORECASE),
}
ENABLED_FLAG = re.compile(
    r"\b(video|group[_-]?rooms?|direct[_-]?messages?|public[_-]?feed|minor[_-]?accounts?|"
    r"cash[_-]?wagering|gender[_-]?matching)[._-]?enabled\s*[:=]\s*[\"']?true\b",
    re.IGNORECASE,
)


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
        patterns = {"enabled-prohibited-feature": ENABLED_FLAG, **RULES}
        for rule, pattern in patterns.items():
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
