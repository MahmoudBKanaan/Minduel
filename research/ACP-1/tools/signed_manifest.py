#!/usr/bin/env python3
"""Build and verify signed ACP-1 publication manifests (KB §10.3).

Canonical payload (signature covers everything except the signature object):
  assessment_id, assessment_version, approval_state, content_hash, weight_hash,
  calibration_version, analysis_commit, approvers, signed_at, optional fields.

PRODUCTION_APPROVED requires distinct author and reviewer (and production_approver
when provided). Backend publication must reject any other approval_state.
"""

from __future__ import annotations

import argparse
import hashlib
import hmac
import json
import sys
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Mapping, Sequence

APPROVAL_STATES = frozenset(
    {"CANDIDATE", "PILOT", "CALIBRATED", "PRODUCTION_APPROVED", "REJECTED", "DEPRECATED"}
)
PRODUCTION = "PRODUCTION_APPROVED"


class ManifestError(ValueError):
    pass


def _sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def canonical_payload_bytes(manifest: Mapping[str, Any]) -> bytes:
    body = {k: v for k, v in manifest.items() if k != "signature"}
    return json.dumps(body, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")


def sign_payload(payload: bytes, *, alg: str = "HMAC-SHA256", secret: bytes | None = None) -> dict[str, str]:
    if alg == "DEV-UNSIGNED":
        return {"alg": alg, "value": _sha256_hex(payload), "key_id": "dev"}
    if alg == "SHA256-DETACHED":
        return {"alg": alg, "value": _sha256_hex(payload)}
    if alg == "HMAC-SHA256":
        if not secret:
            raise ManifestError("HMAC-SHA256 requires secret")
        digest = hmac.new(secret, payload, hashlib.sha256).hexdigest()
        return {"alg": alg, "value": digest, "key_id": "local"}
    raise ManifestError(f"unsupported alg {alg}")


def verify_signature(manifest: Mapping[str, Any], *, secret: bytes | None = None) -> bool:
    sig = manifest.get("signature")
    if not isinstance(sig, Mapping):
        return False
    alg = str(sig.get("alg", ""))
    expected = sign_payload(canonical_payload_bytes(manifest), alg=alg, secret=secret)
    return hmac.compare_digest(str(sig.get("value", "")), expected["value"])


def weight_matrix_hash(weights: Sequence[Sequence[float | str | int]]) -> str:
    """Hash 100×32 (or N×32) matrix as canonical CSV of 6-decimal strings."""
    lines = []
    for row in weights:
        if len(row) != 32:
            raise ManifestError("each weight row must have 32 dimensions")
        cells = []
        for w in row:
            cells.append(f"{float(w):.6f}")
        lines.append(",".join(cells))
    return _sha256_hex("\n".join(lines).encode("utf-8"))


def build_manifest(
    *,
    assessment_version: str,
    approval_state: str,
    content_hash: str,
    weight_hash: str,
    calibration_version: str,
    analysis_commit: str,
    author_id: str,
    reviewer_id: str,
    production_approver_id: str | None = None,
    vector_algorithm_version: str = "AV-1",
    item_quality_document_hash: str | None = None,
    evidence_paths: Sequence[str] | None = None,
    signed_at: str | None = None,
    alg: str = "SHA256-DETACHED",
    secret: bytes | None = None,
    notes: str | None = None,
) -> dict[str, Any]:
    state = approval_state.strip().upper()
    if state not in APPROVAL_STATES:
        raise ManifestError(f"invalid approval_state {approval_state!r}")
    if author_id.strip().lower() == reviewer_id.strip().lower():
        raise ManifestError("author_id and reviewer_id must differ")
    if state == PRODUCTION:
        if not production_approver_id:
            raise ManifestError("PRODUCTION_APPROVED requires production_approver_id")
        if production_approver_id.strip().lower() in {
            author_id.strip().lower(),
            reviewer_id.strip().lower(),
        }:
            raise ManifestError("production_approver_id must differ from author and reviewer")

    for label, h in (("content_hash", content_hash), ("weight_hash", weight_hash)):
        if len(h) != 64 or any(c not in "0123456789abcdef" for c in h.lower()):
            raise ManifestError(f"{label} must be 64 hex chars")

    manifest: dict[str, Any] = {
        "schema_version": "1.0",
        "assessment_id": "ACP-1",
        "assessment_version": assessment_version,
        "approval_state": state,
        "content_hash": content_hash.lower(),
        "weight_hash": weight_hash.lower(),
        "calibration_version": calibration_version,
        "analysis_commit": analysis_commit,
        "vector_algorithm_version": vector_algorithm_version,
        "approvers": {
            "author_id": author_id,
            "reviewer_id": reviewer_id,
            "production_approver_id": production_approver_id,
        },
        "signed_at": signed_at or datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    }
    if item_quality_document_hash:
        manifest["item_quality_document_hash"] = item_quality_document_hash.lower()
    if evidence_paths:
        manifest["evidence_paths"] = list(evidence_paths)
    if notes:
        manifest["notes"] = notes

    payload = canonical_payload_bytes(manifest)
    manifest["signature"] = sign_payload(payload, alg=alg, secret=secret)
    return manifest


def assert_publication_allowed(manifest: Mapping[str, Any], *, secret: bytes | None = None) -> None:
    """Backend-equivalent gate: only PRODUCTION_APPROVED with valid signature."""
    state = str(manifest.get("approval_state", ""))
    if state != PRODUCTION:
        raise ManifestError(
            f"publication rejected: approval_state is {state!r}, require {PRODUCTION}"
        )
    if not verify_signature(manifest, secret=secret):
        raise ManifestError("publication rejected: invalid manifest signature")
    approvers = manifest.get("approvers") or {}
    if approvers.get("author_id") == approvers.get("reviewer_id"):
        raise ManifestError("publication rejected: author equals reviewer")


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="ACP-1 signed manifest tool")
    sub = parser.add_subparsers(dest="cmd", required=True)

    b = sub.add_parser("build", help="Build signed manifest")
    b.add_argument("--assessment-version", required=True)
    b.add_argument("--approval-state", required=True)
    b.add_argument("--content-hash", required=True)
    b.add_argument("--weight-hash", required=True)
    b.add_argument("--calibration-version", required=True)
    b.add_argument("--analysis-commit", required=True)
    b.add_argument("--author-id", required=True)
    b.add_argument("--reviewer-id", required=True)
    b.add_argument("--production-approver-id", default=None)
    b.add_argument("--out", type=Path, required=True)
    b.add_argument("--alg", default="SHA256-DETACHED")
    b.add_argument("--hmac-secret", default=None)

    v = sub.add_parser("verify", help="Verify signature")
    v.add_argument("manifest", type=Path)
    v.add_argument("--hmac-secret", default=None)

    p = sub.add_parser("assert-publishable", help="Fail unless PRODUCTION_APPROVED + valid sig")
    p.add_argument("manifest", type=Path)
    p.add_argument("--hmac-secret", default=None)

    args = parser.parse_args(list(argv) if argv is not None else None)
    secret = args.hmac_secret.encode("utf-8") if getattr(args, "hmac_secret", None) else None

    if args.cmd == "build":
        man = build_manifest(
            assessment_version=args.assessment_version,
            approval_state=args.approval_state,
            content_hash=args.content_hash,
            weight_hash=args.weight_hash,
            calibration_version=args.calibration_version,
            analysis_commit=args.analysis_commit,
            author_id=args.author_id,
            reviewer_id=args.reviewer_id,
            production_approver_id=args.production_approver_id,
            alg=args.alg,
            secret=secret,
        )
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(json.dumps(man, indent=2) + "\n", encoding="utf-8")
        print(f"wrote {args.out} state={man['approval_state']}")
        return 0

    data = json.loads(Path(args.manifest).read_text(encoding="utf-8"))
    if args.cmd == "verify":
        ok = verify_signature(data, secret=secret)
        print("OK" if ok else "FAIL")
        return 0 if ok else 1

    try:
        assert_publication_allowed(data, secret=secret)
    except ManifestError as ex:
        print(f"FAIL: {ex}", file=sys.stderr)
        return 1
    print("OK: publishable")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
