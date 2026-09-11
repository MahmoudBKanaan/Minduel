#!/usr/bin/env python3
"""Scan logs, traces and metric labels for forbidden telemetry values (KB NFR-016 / NFR-037).

Ticket 2134. Designed to consume JSONL artefacts from full E2E runs (or fixtures) and fail
when restricted material appears in log bodies, span attributes, or metric label keys/values.
Does not require a live cluster.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Iterable

# Forbidden patterns (case-insensitive) for values / keys in telemetry.
FORBIDDEN_KEY_PATTERNS = [
    re.compile(r"^account[_\.]?id$", re.I),
    re.compile(r"^participant[_\.]?id$", re.I),
    re.compile(r"^enduser\.id$", re.I),
    re.compile(r"^alias$", re.I),
    re.compile(r"affinity[_\.]?vector", re.I),
    re.compile(r"report[_\.]?note", re.I),
    re.compile(r"access[_\.]?token", re.I),
    re.compile(r"refresh[_\.]?token", re.I),
    re.compile(r"^authorization$", re.I),
    re.compile(r"^cookie$", re.I),
    re.compile(r"http\.request\.body", re.I),
    re.compile(r"http\.response\.body", re.I),
    re.compile(r"^request\.body$", re.I),
    re.compile(r"^response\.body$", re.I),
]

FORBIDDEN_VALUE_PATTERNS = [
    re.compile(r"(?i)bearer\s+[A-Za-z0-9\-._~+/]+=*"),
    re.compile(r"(?i)(access|refresh)[_-]?token\s*[=:]\s*\S+"),
    re.compile(r"(?i)affinity[_-]?vector\s*[=:]\s*[\[{]"),
    re.compile(r"(?i)report[_-]?note\s*[=:]\s*.+"),
    re.compile(r"(?i)alias\s*[=:]\s*\S+"),
    re.compile(r"(?i)account[_-]?id\s*[=:]\s*[0-9a-f\-]{8,}"),
    re.compile(
        r"(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    ),  # raw UUID as label value is high-cardinality / often identity
    re.compile(r"(?i)eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+"),  # JWT-like
]

# Allow-list for metric label *keys* that are known-safe (others still scanned for bad values).
# UUID ban on values still applies unless key is environment/release/status class etc.


@dataclass
class Finding:
    channel: str  # log | trace | metric
    location: str
    reason: str
    sample: str


@dataclass
class ScanResult:
    findings: list[Finding] = field(default_factory=list)

    @property
    def ok(self) -> bool:
        return not self.findings

    def fail_message(self) -> str:
        lines = [f"Telemetry redaction scanner failed with {len(self.findings)} finding(s):"]
        for f in self.findings[:50]:
            lines.append(f"  [{f.channel}] {f.location}: {f.reason} :: {f.sample[:120]}")
        if len(self.findings) > 50:
            lines.append(f"  ... and {len(self.findings) - 50} more")
        return "\n".join(lines)


def _key_forbidden(key: str) -> bool:
    return any(p.search(key) for p in FORBIDDEN_KEY_PATTERNS)


def _value_forbidden(value: str) -> str | None:
    if value is None:
        return None
    text = str(value)
    if not text:
        return None
    for p in FORBIDDEN_VALUE_PATTERNS:
        if p.search(text):
            return f"value matches {p.pattern}"
    return None


def scan_labels(channel: str, location: str, labels: dict[str, Any], result: ScanResult) -> None:
    if not isinstance(labels, dict):
        return
    for key, val in labels.items():
        if _key_forbidden(str(key)):
            result.findings.append(
                Finding(channel, location, f"forbidden label key '{key}'", str(val)[:80])
            )
        reason = _value_forbidden(val)
        if reason:
            # environment/release may be free-form but not UUIDs of accounts — still flag UUID values
            result.findings.append(
                Finding(channel, f"{location}.{key}", reason, str(val)[:80])
            )


def scan_log_record(record: dict[str, Any], index: int, result: ScanResult) -> None:
    loc = f"log[{index}]"
    body = record.get("body") or record.get("message") or record.get("msg") or ""
    reason = _value_forbidden(body)
    if reason:
        result.findings.append(Finding("log", loc, reason, str(body)[:120]))
    attrs = record.get("attributes") or record.get("labels") or {}
    scan_labels("log", loc, attrs, result)


def scan_span(span: dict[str, Any], index: int, result: ScanResult) -> None:
    loc = f"span[{index}]"
    attrs = span.get("attributes") or {}
    # attributes may be list of {key,value} (OTLP) or dict
    if isinstance(attrs, list):
        as_dict = {}
        for item in attrs:
            if isinstance(item, dict) and "key" in item:
                v = item.get("value", {})
                if isinstance(v, dict):
                    as_dict[item["key"]] = (
                        v.get("stringValue")
                        or v.get("intValue")
                        or v.get("boolValue")
                        or json.dumps(v)
                    )
                else:
                    as_dict[item["key"]] = v
        attrs = as_dict
    scan_labels("trace", loc, attrs, result)
    for banned in (
        "http.request.body",
        "http.response.body",
        "request.body",
        "response.body",
    ):
        if banned in attrs:
            result.findings.append(
                Finding("trace", loc, f"restricted body attribute present: {banned}", str(attrs[banned])[:80])
            )


def scan_metric(metric: dict[str, Any], index: int, result: ScanResult) -> None:
    loc = f"metric[{index}]:{metric.get('name', '?')}"
    for dp_i, dp in enumerate(metric.get("datapoints") or metric.get("dataPoints") or []):
        labels = dp.get("labels") or dp.get("attributes") or {}
        if isinstance(labels, list):
            as_dict = {}
            for item in labels:
                if isinstance(item, dict) and "key" in item:
                    as_dict[item["key"]] = item.get("value")
            labels = as_dict
        scan_labels("metric", f"{loc}.dp[{dp_i}]", labels, result)


def scan_payload(payload: Any, result: ScanResult) -> None:
    if payload is None:
        return
    if isinstance(payload, list):
        for i, item in enumerate(payload):
            if not isinstance(item, dict):
                continue
            kind = (item.get("type") or item.get("channel") or "").lower()
            if kind in {"log", "logs"} or "body" in item or "message" in item:
                scan_log_record(item, i, result)
            elif kind in {"span", "trace"} or "spanId" in item or "traceId" in item:
                scan_span(item, i, result)
            elif kind in {"metric", "metrics"} or "datapoints" in item or "dataPoints" in item:
                scan_metric(item, i, result)
            else:
                # Heuristic dump
                if "attributes" in item and ("traceId" in item or "span_id" in item):
                    scan_span(item, i, result)
                elif "body" in item:
                    scan_log_record(item, i, result)
                else:
                    scan_labels("metric", f"item[{i}]", item.get("labels") or {}, result)
        return
    if isinstance(payload, dict):
        if "logs" in payload:
            scan_payload(payload["logs"], result)
        if "spans" in payload or "traces" in payload:
            scan_payload(payload.get("spans") or payload.get("traces"), result)
        if "metrics" in payload:
            scan_payload(payload["metrics"], result)
        if "resourceSpans" in payload:  # OTLP export
            for rs in payload["resourceSpans"]:
                for ss in rs.get("scopeSpans") or []:
                    for i, span in enumerate(ss.get("spans") or []):
                        scan_span(span, i, result)


def scan_jsonl_file(path: Path) -> ScanResult:
    result = ScanResult()
    with path.open(encoding="utf-8") as fh:
        for line_no, line in enumerate(fh, 1):
            line = line.strip()
            if not line:
                continue
            try:
                obj = json.loads(line)
            except json.JSONDecodeError as exc:
                result.findings.append(
                    Finding("log", f"{path.name}:{line_no}", f"invalid JSON: {exc}", line[:80])
                )
                continue
            scan_payload(obj if isinstance(obj, list) else [obj], result)
    return result


def scan_json_file(path: Path) -> ScanResult:
    result = ScanResult()
    with path.open(encoding="utf-8") as fh:
        data = json.load(fh)
    scan_payload(data, result)
    return result


def scan_paths(paths: Iterable[Path]) -> ScanResult:
    merged = ScanResult()
    for path in paths:
        if not path.exists():
            merged.findings.append(
                Finding("log", str(path), "path does not exist", "")
            )
            continue
        if path.is_dir():
            for child in sorted(path.rglob("*")):
                if child.suffix == ".jsonl":
                    part = scan_jsonl_file(child)
                    merged.findings.extend(part.findings)
                elif child.suffix == ".json":
                    part = scan_json_file(child)
                    merged.findings.extend(part.findings)
        elif path.suffix == ".jsonl":
            part = scan_jsonl_file(path)
            merged.findings.extend(part.findings)
        elif path.suffix == ".json":
            part = scan_json_file(path)
            merged.findings.extend(part.findings)
        else:
            # Treat as JSONL text
            part = scan_jsonl_file(path)
            merged.findings.extend(part.findings)
    return merged


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "paths",
        nargs="+",
        type=Path,
        help="JSON/JSONL files or directories of E2E telemetry artefacts",
    )
    args = parser.parse_args(argv)
    result = scan_paths(args.paths)
    if result.ok:
        print("telemetry redaction scanner: OK (no forbidden values)")
        return 0
    print(result.fail_message(), file=sys.stderr)
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
