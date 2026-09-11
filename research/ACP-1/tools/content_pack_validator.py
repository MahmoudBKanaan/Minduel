#!/usr/bin/env python3
"""Validate ACP-1 assessment content packs (KB §10.3).

Checks:
  - exactly 100 stable item IDs
  - two localisations (en, ar) per item
  - response labels / encoding
  - exactly 32 signed weights per item
  - reverse keys
  - consistency pairs
  - item quality coefficients
  - lifecycle and content hashes

Candidate sparse packs (single-language export) are rejected unless
``allow_sparse_candidate=True`` (academic-only path).
"""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Iterable, Mapping, Sequence

DIMENSION_COUNT = 32
ITEM_COUNT = 100
REQUIRED_LOCALES = ("en", "ar")
SHA256_RE = re.compile(r"^[0-9a-fA-F]{64}$")

# Lifecycle values accepted by the research/publication validator.
# Production approval is an evidence gate; packs may declare candidacy states.
ALLOWED_LIFECYCLES = frozenset(
    {
        "DRAFT",
        "PILOT",
        "candidate_not_production_approved",
        "CANDIDATE",
        "IN_REVIEW",
        "PRODUCTION_APPROVED",
        "DEPRECATED",
        "REJECTED",
    }
)

PRODUCTION_LIFECYCLES = frozenset({"PRODUCTION_APPROVED"})


@dataclass
class ValidationIssue:
    code: str
    message: str
    path: str = ""

    def format(self) -> str:
        if self.path:
            return f"[{self.code}] {self.path}: {self.message}"
        return f"[{self.code}] {self.message}"


@dataclass
class ValidationResult:
    ok: bool
    issues: list[ValidationIssue] = field(default_factory=list)

    def extend(self, issues: Iterable[ValidationIssue]) -> None:
        self.issues.extend(issues)
        if issues:
            self.ok = False

    def error(self, code: str, message: str, path: str = "") -> None:
        self.issues.append(ValidationIssue(code, message, path))
        self.ok = False


def _as_mapping(value: Any, path: str, result: ValidationResult) -> Mapping[str, Any] | None:
    if not isinstance(value, Mapping):
        result.error("TYPE", f"expected object, got {type(value).__name__}", path)
        return None
    return value


def _sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def canonical_content_bytes(pack: Mapping[str, Any]) -> bytes:
    """Canonical JSON for hash verification (exclude hash fields themselves)."""
    excluded = {"contentHash", "content_hash", "pack_sha256", "sha256"}
    reduced = {k: v for k, v in pack.items() if k not in excluded}
    return json.dumps(reduced, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode(
        "utf-8"
    )


def load_pack(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8"))


def _get_items(pack: Mapping[str, Any]) -> list[Any]:
    items = pack.get("items")
    if items is None:
        return []
    if not isinstance(items, list):
        return []
    return items


def _item_id(item: Mapping[str, Any]) -> str | None:
    for key in ("stableKey", "id", "item_id"):
        val = item.get(key)
        if isinstance(val, str) and val.strip():
            return val.strip()
    return None


def _item_weights(item: Mapping[str, Any]) -> Sequence[Any] | None:
    weights = item.get("weights")
    if isinstance(weights, list):
        return weights
    # Sparse candidate export: single primary dimension + weight_sign
    if "weight_sign" in item and "dimension_id" in item:
        return None
    return None


def _item_localisations(item: Mapping[str, Any]) -> Mapping[str, Any] | None:
    locs = item.get("localisations") or item.get("localizations")
    if isinstance(locs, Mapping):
        return locs
    return None


def _reverse_key(item: Mapping[str, Any]) -> bool | None:
    if "reverseKey" in item:
        return bool(item["reverseKey"])
    if "reverse_key" in item:
        return bool(item["reverse_key"])
    # Derive from sparse candidate fields when present
    if "weight_sign" in item:
        try:
            return int(item["weight_sign"]) < 0
        except (TypeError, ValueError):
            return None
    if str(item.get("high_pole_option", "")).upper() == "B" and item.get("weight_sign") is None:
        return True
    return None


def _item_quality(item: Mapping[str, Any]) -> float | None:
    for key in ("itemQuality", "item_quality", "quality_coefficient"):
        if key in item:
            try:
                return float(item[key])
            except (TypeError, ValueError):
                return None
    return None


def _response_encoding(pack: Mapping[str, Any]) -> Mapping[str, Any] | None:
    enc = pack.get("responseEncoding") or pack.get("response_encoding")
    if isinstance(enc, Mapping):
        return enc
    return None


def _lifecycle(pack: Mapping[str, Any]) -> str | None:
    for key in ("lifecycle", "lifecycle_state", "status"):
        val = pack.get(key)
        if isinstance(val, str) and val.strip():
            return val.strip()
    approval = pack.get("approval")
    if isinstance(approval, Mapping) and isinstance(approval.get("status"), str):
        return approval["status"].strip()
    return None


def _content_hash(pack: Mapping[str, Any]) -> str | None:
    for key in ("contentHash", "content_hash", "pack_sha256", "sha256"):
        val = pack.get(key)
        if isinstance(val, str) and val.strip():
            return val.strip()
    return None


def _consistency_pairs(pack: Mapping[str, Any], items: Sequence[Mapping[str, Any]]) -> list[Any]:
    pairs = pack.get("consistencyPairs") or pack.get("consistency_pairs")
    if isinstance(pairs, list) and pairs:
        return pairs
    # Build from per-item consistency_pair_id when present
    buckets: dict[str, list[str]] = {}
    for item in items:
        if not isinstance(item, Mapping):
            continue
        cp = item.get("consistency_pair_id") or item.get("consistencyPairId")
        iid = _item_id(item)
        if isinstance(cp, str) and cp.strip() and iid:
            buckets.setdefault(cp.strip(), []).append(iid)
    derived: list[dict[str, Any]] = []
    for pair_id, members in sorted(buckets.items()):
        if len(members) >= 2:
            derived.append(
                {
                    "pairId": pair_id,
                    "firstStableKey": members[0],
                    "secondStableKey": members[1],
                    "relation": "SAME",
                    "weight": 1.0,
                }
            )
    return derived


def validate_pack(
    pack: Any,
    *,
    allow_sparse_candidate: bool = False,
    verify_hash: bool = True,
    require_production_lifecycle: bool = False,
) -> ValidationResult:
    """Validate an in-memory content pack object."""
    result = ValidationResult(ok=True)
    root = _as_mapping(pack, "$", result)
    if root is None:
        return result

    # --- top-level identity ---
    assessment_id = root.get("assessmentId") or root.get("assessment_id") or root.get("content_id")
    if assessment_id != "ACP-1":
        result.error(
            "ASSESSMENT_ID",
            f"assessment id must be ACP-1, got {assessment_id!r}",
            "assessment_id",
        )

    lifecycle = _lifecycle(root)
    if lifecycle is None:
        result.error("LIFECYCLE", "lifecycle / status is required", "lifecycle")
    elif lifecycle not in ALLOWED_LIFECYCLES and lifecycle not in {
        "NOT_APPROVED",
        "IN_REVIEW",
        "REJECTED",
    }:
        result.error("LIFECYCLE", f"unknown lifecycle value {lifecycle!r}", "lifecycle")
    elif require_production_lifecycle and lifecycle not in PRODUCTION_LIFECYCLES:
        result.error(
            "LIFECYCLE",
            f"production validation requires PRODUCTION_APPROVED, got {lifecycle!r}",
            "lifecycle",
        )

    enc = _response_encoding(root)
    if enc is None:
        result.error("RESPONSE_ENCODING", "response_encoding is required", "response_encoding")
    else:
        a = enc.get("A")
        b = enc.get("B")
        if a not in (1, -1) or b not in (1, -1):
            result.error(
                "RESPONSE_ENCODING",
                "labels A and B must encode to +1 or -1",
                "response_encoding",
            )
        if a == b:
            result.error(
                "RESPONSE_ENCODING",
                "A and B must map to opposite polarities",
                "response_encoding",
            )

    content_hash = _content_hash(root)
    if content_hash is None:
        result.error("HASH", "content hash (contentHash/sha256) is required", "contentHash")
    elif not SHA256_RE.match(content_hash):
        result.error("HASH", "content hash must be 64 hex characters", "contentHash")
    elif verify_hash:
        expected = _sha256_hex(canonical_content_bytes(root))
        if content_hash.lower() != expected.lower():
            # Manifest-style packs may hash a sibling file; soft-check only when items carry full body
            if root.get("items") and not root.get("path"):
                result.error(
                    "HASH_MISMATCH",
                    f"content hash does not match canonical payload (expected {expected})",
                    "contentHash",
                )

    raw_items = _get_items(root)
    if len(raw_items) != ITEM_COUNT:
        result.error(
            "ITEM_COUNT",
            f"expected exactly {ITEM_COUNT} items, got {len(raw_items)}",
            "items",
        )

    items: list[Mapping[str, Any]] = []
    ids: list[str] = []
    for idx, raw in enumerate(raw_items):
        path = f"items[{idx}]"
        item = _as_mapping(raw, path, result)
        if item is None:
            continue
        items.append(item)
        iid = _item_id(item)
        if iid is None:
            result.error("ITEM_ID", "stable item id is required", path)
        else:
            ids.append(iid)

    if len(ids) != len(set(ids)):
        seen: set[str] = set()
        for iid in ids:
            if iid in seen:
                result.error("ITEM_ID", f"duplicate item id {iid}", "items")
            seen.add(iid)

    sparse_detected = False
    for idx, item in enumerate(items):
        path = f"items[{idx}]"
        weights = _item_weights(item)
        if weights is None:
            sparse_detected = True
            if not allow_sparse_candidate:
                result.error(
                    "WEIGHTS",
                    "exactly 32 signed weights required (sparse candidate not allowed)",
                    f"{path}.weights",
                )
            else:
                # sparse: require primary dimension + sign
                dim = item.get("dimension_id") or item.get("primaryDimensionId")
                sign = item.get("weight_sign") or item.get("sourceWeightSign")
                if dim is None or sign is None:
                    result.error(
                        "WEIGHTS_SPARSE",
                        "sparse item needs dimension_id and weight_sign",
                        path,
                    )
        else:
            if len(weights) != DIMENSION_COUNT:
                result.error(
                    "WEIGHTS",
                    f"expected {DIMENSION_COUNT} weights, got {len(weights)}",
                    f"{path}.weights",
                )
            for w_i, w in enumerate(weights):
                if not isinstance(w, (int, float)) or isinstance(w, bool):
                    result.error("WEIGHTS", f"weight[{w_i}] must be number", f"{path}.weights")
                elif not (-1.0 <= float(w) <= 1.0):
                    result.error(
                        "WEIGHTS",
                        f"weight[{w_i}]={w} outside [-1,1]",
                        f"{path}.weights",
                    )

        rk = _reverse_key(item)
        if rk is None and not allow_sparse_candidate:
            result.error("REVERSE_KEY", "reverseKey boolean is required", f"{path}.reverseKey")

        quality = _item_quality(item)
        if quality is None:
            if not allow_sparse_candidate:
                result.error(
                    "COEFFICIENT",
                    "itemQuality coefficient in [0,1] is required",
                    f"{path}.itemQuality",
                )
        elif not (0.0 <= quality <= 1.0):
            result.error(
                "COEFFICIENT",
                f"itemQuality {quality} outside [0,1]",
                f"{path}.itemQuality",
            )

        locs = _item_localisations(item)
        if locs is None:
            if allow_sparse_candidate and isinstance(item.get("question") or item.get("option_a"), str):
                # single-language export
                lang = root.get("language")
                if lang not in REQUIRED_LOCALES:
                    result.error(
                        "LOCALISATION",
                        "sparse pack language must be en or ar",
                        "language",
                    )
                for label_key in ("option_a", "optionA", "option_b", "optionB"):
                    # at least one pair style
                    pass
                opt_a = item.get("option_a") or item.get("optionA")
                opt_b = item.get("option_b") or item.get("optionB")
                stem = item.get("question") or item.get("wording")
                if not (isinstance(opt_a, str) and opt_a.strip() and isinstance(opt_b, str) and opt_b.strip()):
                    result.error(
                        "RESPONSE_LABELS",
                        "option A/B labels required",
                        path,
                    )
                if not (isinstance(stem, str) and stem.strip()):
                    result.error("LOCALISATION", "item wording/question required", path)
            else:
                result.error(
                    "LOCALISATION",
                    "localisations.en and localisations.ar are required",
                    f"{path}.localisations",
                )
        else:
            for locale in REQUIRED_LOCALES:
                loc = locs.get(locale)
                loc_path = f"{path}.localisations.{locale}"
                if not isinstance(loc, Mapping):
                    result.error("LOCALISATION", f"missing locale {locale}", loc_path)
                    continue
                wording = loc.get("wording") or loc.get("question")
                opt_a = loc.get("optionA") or loc.get("option_a")
                opt_b = loc.get("optionB") or loc.get("option_b")
                if not (isinstance(wording, str) and wording.strip()):
                    result.error("LOCALISATION", "wording required", loc_path)
                if not (isinstance(opt_a, str) and opt_a.strip() and isinstance(opt_b, str) and opt_b.strip()):
                    result.error("RESPONSE_LABELS", "optionA and optionB required", loc_path)
                wh = loc.get("wordingHash") or loc.get("wording_hash")
                if wh is not None and not (isinstance(wh, str) and SHA256_RE.match(wh)):
                    result.error("HASH", "wordingHash must be 64 hex chars", f"{loc_path}.wordingHash")

    if sparse_detected and not allow_sparse_candidate:
        # already errored per item; add summary
        result.error(
            "SPARSE_PACK",
            "pack uses sparse single-dimension weights; full 100×32 matrix required",
            "items",
        )

    # dimensions optional but if present must be 32
    dims = root.get("dimensions")
    if isinstance(dims, list) and dims and len(dims) != DIMENSION_COUNT:
        result.error(
            "DIMENSIONS",
            f"dimensions list must have {DIMENSION_COUNT} entries when present",
            "dimensions",
        )

    pairs = _consistency_pairs(root, items)
    if not pairs:
        result.error(
            "CONSISTENCY_PAIRS",
            "at least one consistency pair is required",
            "consistencyPairs",
        )
    else:
        id_set = set(ids)
        for p_i, pair in enumerate(pairs):
            ppath = f"consistencyPairs[{p_i}]"
            if not isinstance(pair, Mapping):
                result.error("CONSISTENCY_PAIRS", "pair must be object", ppath)
                continue
            a = pair.get("firstStableKey") or pair.get("first_item_id")
            b = pair.get("secondStableKey") or pair.get("second_item_id")
            if a not in id_set or b not in id_set:
                result.error(
                    "CONSISTENCY_PAIRS",
                    f"pair references unknown items {a!r}, {b!r}",
                    ppath,
                )
            rel = pair.get("relation")
            if rel is not None and rel not in ("SAME", "OPPOSED", "same", "opposed"):
                result.error("CONSISTENCY_PAIRS", f"invalid relation {rel!r}", ppath)
            weight = pair.get("weight")
            if weight is not None:
                try:
                    wf = float(weight)
                    if not (0.0 <= wf <= 1.0):
                        result.error("CONSISTENCY_PAIRS", "pair weight must be in [0,1]", ppath)
                except (TypeError, ValueError):
                    result.error("CONSISTENCY_PAIRS", "pair weight must be numeric", ppath)

    # two-person approval fields when production lifecycle
    if lifecycle in PRODUCTION_LIFECYCLES:
        author = root.get("authorId") or root.get("author_id")
        reviewer = root.get("reviewerId") or root.get("reviewer_id")
        if not author or not reviewer:
            result.error(
                "TWO_PERSON",
                "PRODUCTION_APPROVED packs require authorId and reviewerId",
                "approval",
            )
        elif author == reviewer:
            result.error(
                "TWO_PERSON",
                "authorId and reviewerId must differ (BR-053)",
                "approval",
            )

    return result


def validate_bilingual_directory(
    directory: Path,
    *,
    allow_sparse_candidate: bool = False,
) -> ValidationResult:
    """Validate a directory containing en.json, ar.json and optional manifest.json."""
    result = ValidationResult(ok=True)
    en_path = directory / "en.json"
    ar_path = directory / "ar.json"
    if not en_path.is_file():
        result.error("LOCALISATION", f"missing {en_path}", "en.json")
    if not ar_path.is_file():
        result.error("LOCALISATION", f"missing {ar_path}", "ar.json")
    if not result.ok:
        return result

    en_pack = load_pack(en_path)
    ar_pack = load_pack(ar_path)
    en_map = _as_mapping(en_pack, "en.json", result)
    ar_map = _as_mapping(ar_pack, "ar.json", result)
    if en_map is None or ar_map is None:
        return result

    # Merge into bilingual pack for full validation when both are sparse
    en_items = _get_items(en_map)
    ar_items = _get_items(ar_map)
    if len(en_items) != ITEM_COUNT or len(ar_items) != ITEM_COUNT:
        result.error(
            "ITEM_COUNT",
            f"en and ar must each have {ITEM_COUNT} items",
            "items",
        )
        return result

    merged_items: list[dict[str, Any]] = []
    for i in range(ITEM_COUNT):
        en_item = en_items[i] if isinstance(en_items[i], Mapping) else {}
        ar_item = ar_items[i] if isinstance(ar_items[i], Mapping) else {}
        if not isinstance(en_item, Mapping) or not isinstance(ar_item, Mapping):
            result.error("TYPE", "item must be object", f"items[{i}]")
            continue
        eid = _item_id(en_item) or f"ITEM-{i+1:03d}"
        weights = en_item.get("weights")
        if not isinstance(weights, list):
            # expand sparse
            if allow_sparse_candidate:
                weights = [0.0] * DIMENSION_COUNT
                dim = int(en_item.get("dimension_id") or 1)
                sign = float(en_item.get("weight_sign") or 1)
                if 1 <= dim <= DIMENSION_COUNT:
                    weights[dim - 1] = sign
            else:
                result.error("WEIGHTS", "full weights required", f"items[{i}].weights")
                weights = [0.0] * DIMENSION_COUNT
        merged_items.append(
            {
                "stableKey": eid,
                "ordinal": en_item.get("order") or en_item.get("ordinal") or (i + 1),
                "reverseKey": _reverse_key(en_item) if _reverse_key(en_item) is not None else False,
                "itemQuality": _item_quality(en_item) if _item_quality(en_item) is not None else 0.0,
                "weights": weights,
                "localisations": {
                    "en": {
                        "wording": en_item.get("question") or en_item.get("wording") or "",
                        "optionA": en_item.get("option_a") or en_item.get("optionA") or "",
                        "optionB": en_item.get("option_b") or en_item.get("optionB") or "",
                    },
                    "ar": {
                        "wording": ar_item.get("question") or ar_item.get("wording") or "",
                        "optionA": ar_item.get("option_a") or ar_item.get("optionA") or "",
                        "optionB": ar_item.get("option_b") or ar_item.get("optionB") or "",
                    },
                },
                "consistency_pair_id": en_item.get("consistency_pair_id") or "",
            }
        )

    lifecycle = _lifecycle(en_map) or "candidate_not_production_approved"
    enc = _response_encoding(en_map) or {"A": 1, "B": -1}
    body = {
        "assessment_id": "ACP-1",
        "lifecycle": lifecycle,
        "response_encoding": enc,
        "items": merged_items,
        "consistency_pairs": _consistency_pairs(en_map, [m for m in en_items if isinstance(m, Mapping)]),
    }
    digest = _sha256_hex(canonical_content_bytes(body))
    body["contentHash"] = digest

    manifest_path = directory / "manifest.json"
    if manifest_path.is_file():
        manifest = load_pack(manifest_path)
        if isinstance(manifest, Mapping):
            m_hash = _content_hash(manifest)
            if m_hash and not SHA256_RE.match(m_hash):
                result.error("HASH", "manifest sha256 invalid", "manifest.json")

    sub = validate_pack(
        body,
        allow_sparse_candidate=False,
        verify_hash=True,
        require_production_lifecycle=False,
    )
    result.extend(sub.issues)
    result.ok = result.ok and sub.ok
    return result


def validate_path(
    path: Path,
    *,
    allow_sparse_candidate: bool = False,
    verify_hash: bool = True,
    require_production_lifecycle: bool = False,
) -> ValidationResult:
    if path.is_dir():
        return validate_bilingual_directory(path, allow_sparse_candidate=allow_sparse_candidate)
    pack = load_pack(path)
    return validate_pack(
        pack,
        allow_sparse_candidate=allow_sparse_candidate,
        verify_hash=verify_hash,
        require_production_lifecycle=require_production_lifecycle,
    )


def main(argv: Sequence[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Validate ACP-1 content packs (KB §10.3)")
    parser.add_argument("path", type=Path, help="Pack JSON file or bilingual directory")
    parser.add_argument(
        "--allow-sparse-candidate",
        action="store_true",
        help="Allow single-language sparse weight packs (not production)",
    )
    parser.add_argument(
        "--skip-hash-verify",
        action="store_true",
        help="Check hash format only, do not recompute canonical digest",
    )
    parser.add_argument(
        "--require-production",
        action="store_true",
        help="Require PRODUCTION_APPROVED lifecycle and two-person fields",
    )
    args = parser.parse_args(list(argv) if argv is not None else None)

    result = validate_path(
        args.path,
        allow_sparse_candidate=args.allow_sparse_candidate,
        verify_hash=not args.skip_hash_verify,
        require_production_lifecycle=args.require_production,
    )
    for issue in result.issues:
        print(issue.format(), file=sys.stderr)
    if result.ok:
        print("OK: ACP-1 content pack validation passed")
        return 0
    print(f"FAIL: {len(result.issues)} issue(s)", file=sys.stderr)
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
