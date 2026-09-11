#!/usr/bin/env python3
"""Fail when local acceptance artifacts contain secrets or prohibited private content."""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import json
from pathlib import Path
import re
import zipfile


ROOT = Path(__file__).resolve().parents[1]
AUDIO_SUFFIXES = {".aac", ".flac", ".m4a", ".mp3", ".ogg", ".opus", ".wav", ".weba"}
TEXT_SUFFIXES = {
    ".csv", ".html", ".json", ".jsonl", ".log", ".md", ".txt", ".xml", ".yaml", ".yml"
}
PATTERNS = {
    "bearer credential": re.compile(rb"(?i)authorization[^\r\n]{0,32}bearer\s+[A-Za-z0-9._~-]{16,}"),
    "JWT-like credential": re.compile(rb"eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+"),
    "private affinity vector": re.compile(
        rb"(?i)([\"'](?:private[_ .-]*)?affinity[_ .-]*vector[\"']\s*:\s*\[|"
        rb"(?:private[_ .-]*)?affinity[_ .-]*vector\s*=\s*\[)[^\r\n]{8,}"
    ),
    "report narrative": re.compile(rb"(?i)report[_ .-]*(note|narrative)[^\r\n]{0,32}[:=][^\r\n]{4,}"),
    "E2EE key material": re.compile(rb"(?i)e2ee[_ .-]*(key|secret|material)[^\r\n]{0,32}[:=][^\r\n]{8,}"),
}


def secret_values() -> list[bytes]:
    environment = ROOT / ".env.local"
    if not environment.is_file():
        return []
    values: list[bytes] = []
    for raw in environment.read_text(encoding="utf-8").splitlines():
        if "=" not in raw or raw.lstrip().startswith("#"):
            continue
        name, value = raw.split("=", 1)
        if any(marker in name.upper() for marker in ("KEY", "SECRET", "PASSWORD", "TOKEN", "ASSERTION")):
            encoded = value.strip().encode()
            if len(encoded) >= 12:
                values.append(encoded)
    return values


def inspect_payload(label: str, payload: bytes, secrets: list[bytes], findings: list[dict[str, str]]) -> None:
    for secret in secrets:
        if secret in payload:
            findings.append({"path": label, "reason": "exact ignored local secret"})
            break
    for reason, pattern in PATTERNS.items():
        if pattern.search(payload):
            findings.append({"path": label, "reason": reason})


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", action="append", type=Path, default=[])
    parser.add_argument("--report", type=Path, default=ROOT / "build/evidence/local-final-acceptance/artifact-scan.json")
    args = parser.parse_args()
    roots = args.root or [ROOT / "build/evidence", ROOT / "admin-web/test-results", ROOT / "admin-web/playwright-report"]
    secrets = secret_values()
    findings: list[dict[str, str]] = []
    scanned = 0
    for scan_root in roots:
        resolved = scan_root.resolve()
        if not resolved.exists():
            continue
        candidates = [resolved] if resolved.is_file() else resolved.rglob("*")
        for path in candidates:
            if not path.is_file() or path.resolve() == args.report.resolve():
                continue
            relative = str(path.relative_to(ROOT)).replace("\\", "/") if ROOT in path.resolve().parents else str(path)
            if path.suffix.lower() in AUDIO_SUFFIXES:
                findings.append({"path": relative, "reason": "audio artifact"})
                continue
            if path.suffix.lower() == ".zip":
                try:
                    with zipfile.ZipFile(path) as archive:
                        for member in archive.infolist():
                            if member.file_size <= 20_000_000:
                                inspect_payload(f"{relative}!{member.filename}", archive.read(member), secrets, findings)
                                scanned += 1
                except zipfile.BadZipFile:
                    pass
            elif path.suffix.lower() in TEXT_SUFFIXES and path.stat().st_size <= 50_000_000:
                inspect_payload(relative, path.read_bytes(), secrets, findings)
                scanned += 1
    unique = sorted({(item["path"], item["reason"]) for item in findings})
    report = {
        "schemaVersion": "1.0",
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "roots": [str(path.resolve()) for path in roots],
        "scannedPayloads": scanned,
        "findings": [{"path": path, "reason": reason} for path, reason in unique],
        "audioContentCaptured": any(reason == "audio artifact" for _, reason in unique),
        "result": "PASS" if not unique else "FAIL",
    }
    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(json.dumps({"result": report["result"], "scannedPayloads": scanned, "findingCount": len(unique)}))
    return 0 if not unique else 1


if __name__ == "__main__":
    raise SystemExit(main())
