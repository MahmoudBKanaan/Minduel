#!/usr/bin/env python3
"""Reject production emails, tokens, account IDs or report content in test repositories (2168)."""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

# Scan these trees only (test / fixture / dataset code).
DEFAULT_ROOTS = [
    ROOT / "tests",
    ROOT / "tools" / "tests",
    ROOT / "backend" / "test-support",
]

SKIP_DIR_NAMES = {
    "node_modules",
    "target",
    "__pycache__",
    ".git",
    "build",
    "dist",
}

# Allowed synthetic markers
ALLOWED_EMAIL_DOMAINS = (
    "@fixtures.minduel.test",
    "@example.test",
    "@example.invalid",
    "@localhost",
)

PRODUCTION_EMAIL = re.compile(
    r"[A-Za-z0-9._%+-]+@(?!fixtures\.minduel\.test|example\.test|example\.invalid|localhost)[A-Za-z0-9.-]+\.[A-Za-z]{2,}"
)
JWT_LIKE = re.compile(r"eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}")
BEARER = re.compile(r"bearer\s+[A-Za-z0-9\-._~+/]{20,}=*", re.IGNORECASE)
# Pattern body only (no inline flags) so it can be composed safely under Python 3.13+.
RAW_UUID_BODY = (
    r"\b[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\b"
)
RAW_UUID = re.compile(RAW_UUID_BODY, re.IGNORECASE)
# Production-looking report narratives (free text marked as real)
REPORT_CONTENT = re.compile(
    r"(real user reported|production report note|live moderation note)\s*[:=]\s*.+",
    re.IGNORECASE,
)
# Explicit production account id assignments
PROD_ACCOUNT = re.compile(
    r"(production[_-]?account[_-]?id|prod_account)\s*[:=]\s*\S+",
    re.IGNORECASE,
)
PROD_ACCOUNT_ID_ASSIGNMENT = re.compile(
    r"(production|prod)[_-]?(account|user|participant)[_-]?id\s*[:=]\s*" + RAW_UUID_BODY,
    re.IGNORECASE,
)

TEXT_SUFFIXES = {
    ".py",
    ".java",
    ".kt",
    ".ts",
    ".tsx",
    ".js",
    ".json",
    ".yaml",
    ".yml",
    ".md",
    ".csv",
    ".txt",
    ".sql",
    ".xml",
    ".properties",
}


def is_allowed_email_match(match: str) -> bool:
    lower = match.lower()
    return any(lower.endswith(d) for d in ALLOWED_EMAIL_DOMAINS)


def scan_text(path: Path, text: str) -> list[str]:
    findings: list[str] = []
    for m in PRODUCTION_EMAIL.finditer(text):
        if not is_allowed_email_match(m.group(0)):
            findings.append(f"{path}: production-like email {m.group(0)!r}")
    if JWT_LIKE.search(text):
        findings.append(f"{path}: JWT-like token material")
    if BEARER.search(text):
        findings.append(f"{path}: bearer token material")
    # UUIDs are common in fixtures — only flag when labeled production/account_id=
    for _m in PROD_ACCOUNT_ID_ASSIGNMENT.finditer(text):
        findings.append(f"{path}: production account id assignment")
    if REPORT_CONTENT.search(text):
        findings.append(f"{path}: production-like report content")
    if PROD_ACCOUNT.search(text):
        findings.append(f"{path}: production account marker")
    return findings


def scan_roots(roots: list[Path]) -> list[str]:
    findings: list[str] = []
    for root in roots:
        if not root.exists():
            continue
        for path in root.rglob("*"):
            if not path.is_file():
                continue
            if any(part in SKIP_DIR_NAMES for part in path.parts):
                continue
            if path.suffix.lower() not in TEXT_SUFFIXES:
                continue
            # skip binary-ish large files
            try:
                if path.stat().st_size > 2_000_000:
                    continue
                text = path.read_text(encoding="utf-8", errors="replace")
            except OSError:
                continue
            findings.extend(scan_text(path, text))
    return findings


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "roots",
        nargs="*",
        type=Path,
        default=DEFAULT_ROOTS,
        help="Roots to scan (default: tests, tools/tests, test-support)",
    )
    args = parser.parse_args(argv)
    findings = scan_roots(list(args.roots))
    if findings:
        print(f"scan_test_repo_for_production_data: FAIL ({len(findings)})", file=sys.stderr)
        for f in findings[:50]:
            print(f"  - {f}", file=sys.stderr)
        return 1
    print("scan_test_repo_for_production_data: OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
