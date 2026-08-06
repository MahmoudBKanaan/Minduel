#!/usr/bin/env python3
"""Versioned item-quality coefficient output (KB §10.5 item_quality_k).

Produces a controlled calibration artefact. Manual production edits are forbidden:
``manual_production_edit`` is always false; workflow.channel is fixed to
``controlled_calibration_import``. Applying coefficients to production requires the
backend publication / calibration import path (two-person), not ad-hoc SQL or admin
numeric fields on ACTIVE packs.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Mapping, Sequence

SCHEMA_VERSION = "1.0"
WORKFLOW_CHANNEL = "controlled_calibration_import"


class CoefficientPolicyError(ValueError):
    pass


def _sha256_hex(payload: bytes) -> str:
    return hashlib.sha256(payload).hexdigest()


def build_coefficient_document(
    *,
    assessment_version: str,
    calibration_version: str,
    content_hash: str,
    coefficients: Sequence[Mapping[str, Any]],
    author_id: str,
    reviewer_id: str,
    analysis_commit: str | None = None,
    ticket_id: str | None = None,
    produced_at: str | None = None,
    notes: str | None = None,
) -> dict[str, Any]:
    if author_id.strip().lower() == reviewer_id.strip().lower():
        raise CoefficientPolicyError("author_id and reviewer_id must differ (two-person rule)")
    if not content_hash or len(content_hash) != 64:
        raise CoefficientPolicyError("content_hash must be 64 hex chars")
    cleaned = []
    seen: set[str] = set()
    for row in coefficients:
        iid = str(row["item_id"]).strip()
        if iid in seen:
            raise CoefficientPolicyError(f"duplicate item_id {iid}")
        seen.add(iid)
        q = float(row["item_quality"])
        if not 0.0 <= q <= 1.0:
            raise CoefficientPolicyError(f"item_quality out of range for {iid}")
        cleaned.append(
            {
                "item_id": iid,
                "item_quality": q,
                "n_calibration": int(row.get("n_calibration", 0)),
                "source": row.get("source", "pilot_discrimination"),
            }
        )
    if not cleaned:
        raise CoefficientPolicyError("coefficients required")

    doc: dict[str, Any] = {
        "schema_version": SCHEMA_VERSION,
        "assessment_id": "ACP-1",
        "assessment_version": assessment_version,
        "calibration_version": calibration_version,
        "content_hash": content_hash.lower(),
        "produced_at": produced_at or datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "coefficients": cleaned,
        "workflow": {
            "channel": WORKFLOW_CHANNEL,
            "author_id": author_id,
            "reviewer_id": reviewer_id,
        },
        "manual_production_edit": False,
    }
    if analysis_commit:
        doc["analysis_commit"] = analysis_commit
    if ticket_id:
        doc["workflow"]["ticket_id"] = ticket_id
    if notes:
        doc["notes"] = notes
    return doc


def assert_not_manual_production_edit(doc: Mapping[str, Any]) -> None:
    if doc.get("manual_production_edit") is not False:
        raise CoefficientPolicyError("manual_production_edit must be false")
    channel = (doc.get("workflow") or {}).get("channel")
    if channel != WORKFLOW_CHANNEL:
        raise CoefficientPolicyError(
            f"workflow.channel must be {WORKFLOW_CHANNEL!r}; ad-hoc production edits prohibited"
        )


def coefficients_from_discrimination_report(
    report: Mapping[str, Any],
    *,
    default_quality: float = 0.5,
) -> list[dict[str, Any]]:
    """Map item psychometrics discrimination to [0,1] quality coefficients."""
    out = []
    for row in report.get("discrimination") or []:
        pb = row.get("point_biserial_rest")
        if pb is None or (isinstance(pb, float) and pb != pb):  # NaN
            q = default_quality
            source = "default_uncalibrated"
        else:
            # map correlation roughly from [-1,1] → [0,1]
            q = max(0.0, min(1.0, (float(pb) + 1.0) / 2.0))
            source = "pilot_discrimination"
        out.append(
            {
                "item_id": row["item_id"],
                "item_quality": round(q, 6),
                "n_calibration": int(row.get("n", 0)),
                "source": source,
            }
        )
    return out


def document_hash(doc: Mapping[str, Any]) -> str:
    body = {k: v for k, v in doc.items()}
    payload = json.dumps(body, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")
    return _sha256_hex(payload)


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Build versioned ACP-1 item-quality coefficients")
    parser.add_argument("--assessment-version", required=True)
    parser.add_argument("--calibration-version", required=True)
    parser.add_argument("--content-hash", required=True)
    parser.add_argument("--author-id", required=True)
    parser.add_argument("--reviewer-id", required=True)
    parser.add_argument("--analysis-commit", default=None)
    parser.add_argument("--from-discrimination", type=Path, help="item_psychometrics.json")
    parser.add_argument("--coefficients-json", type=Path, help="explicit coefficients array JSON")
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args(list(argv) if argv is not None else None)

    if args.from_discrimination:
        report = json.loads(args.from_discrimination.read_text(encoding="utf-8"))
        coeffs = coefficients_from_discrimination_report(report)
    elif args.coefficients_json:
        coeffs = json.loads(args.coefficients_json.read_text(encoding="utf-8"))
    else:
        print("provide --from-discrimination or --coefficients-json", file=sys.stderr)
        return 2

    doc = build_coefficient_document(
        assessment_version=args.assessment_version,
        calibration_version=args.calibration_version,
        content_hash=args.content_hash,
        coefficients=coeffs,
        author_id=args.author_id,
        reviewer_id=args.reviewer_id,
        analysis_commit=args.analysis_commit,
    )
    assert_not_manual_production_edit(doc)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(doc, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {args.out} hash={document_hash(doc)[:16]}…")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
