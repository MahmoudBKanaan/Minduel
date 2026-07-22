#!/usr/bin/env python3
"""Generate DRAFT/PILOT acp-1-candidate.json from the supplied ACP-1 source pack."""

from __future__ import annotations

import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]  # Minduel repo root (minduel/backend/assessment/scripts -> up 4)
# parents: scripts, assessment, backend, minduel, Minduel
# wait: scripts=0, assessment=1, backend=2, minduel=3, Minduel=4
SRC = ROOT / "The Intro Questions" / "Minduel_ACP-1_Content_Pack_v0.1.json"
OUT = (
    Path(__file__).resolve().parents[1]
    / "src"
    / "main"
    / "resources"
    / "content"
    / "acp-1-candidate.json"
)

AUTHOR = "a1111111-1111-4111-8111-111111111111"
REVIEWER = "b2222222-2222-4222-8222-222222222222"


def sha256_hex(s: str) -> str:
    return hashlib.sha256(s.encode("utf-8")).hexdigest()


def dense_weights(dimension_id: int, weight_sign: int) -> list[float]:
    w = [0.0] * 32
    w[dimension_id - 1] = float(weight_sign)
    return w


def canonical_body(items: list[dict], consistency: list[dict], meta: dict) -> str:
    lines = [
        meta["assessmentId"],
        meta["semanticVersion"],
        meta["algorithmVersion"],
        meta["lifecycle"],
        meta["authorId"],
        meta["reviewerId"],
    ]
    for it in sorted(items, key=lambda x: x["ordinal"]):
        w = ",".join(f"{x:.6f}" for x in it["weights"])
        en = it["localisations"]["en"]
        ar = it["localisations"]["ar"]
        lines.append(
            f"{it['stableKey']}|{it['ordinal']}|{int(it['reverseKey'])}|{it['itemQuality']:.5f}|{w}"
            f"|en:{en['wording']}|{en['optionA']}|{en['optionB']}"
            f"|ar:{ar['wording']}|{ar['optionA']}|{ar['optionB']}"
        )
    for p in consistency:
        lines.append(
            f"{p['firstStableKey']}|{p['secondStableKey']}|{p['relation']}|{p['weight']:.5f}"
        )
    return "\n".join(lines)


def main() -> None:
    d = json.loads(SRC.read_text(encoding="utf-8"))
    pairs_map: dict[str, list[str]] = {}
    for it in d["items"]:
        cp = (it.get("consistency_pair_id") or "").strip()
        if cp:
            pairs_map.setdefault(cp, []).append(it["id"])

    items: list[dict] = []
    for it in d["items"]:
        dim = int(it["dimension_id"])
        sign = int(it["weight_sign"])
        reverse = sign < 0
        weights = dense_weights(dim, sign)
        en_q = it["question"].strip()
        en_a = it["option_a"].strip()
        en_b = it["option_b"].strip()
        ar_q = f"[مرشح تجريبي — ترجمة غير مراجعة] {en_q}"
        ar_a = f"[تجريبي] {en_a}"
        ar_b = f"[تجريبي] {en_b}"
        items.append(
            {
                "stableKey": it["id"],
                "ordinal": int(it["order"]),
                "reverseKey": reverse,
                "itemQuality": 0.0,
                "weights": weights,
                "localisations": {
                    "en": {
                        "wording": en_q,
                        "optionA": en_a,
                        "optionB": en_b,
                        "wordingHash": sha256_hex(en_q),
                    },
                    "ar": {
                        "wording": ar_q,
                        "optionA": ar_a,
                        "optionB": ar_b,
                        "wordingHash": sha256_hex(ar_q),
                    },
                },
                "primaryDimensionId": dim,
                "sourceWeightSign": sign,
                "itemRole": it.get("item_role", "primary"),
            }
        )

    consistency: list[dict] = []
    for cp_id, keys in sorted(pairs_map.items()):
        if len(keys) >= 2:
            consistency.append(
                {
                    "firstStableKey": keys[0],
                    "secondStableKey": keys[1],
                    "relation": "SAME",
                    "weight": 1.0,
                    "pairId": cp_id,
                }
            )

    meta = {
        "assessmentId": "ACP-1",
        "semanticVersion": "0.1.0-candidate",
        "algorithmVersion": "AV-SPARSE-0.1",
        "lifecycle": "PILOT",
        "authorId": AUTHOR,
        "reviewerId": REVIEWER,
    }
    content_hash = sha256_hex(canonical_body(items, consistency, meta))

    pack = {
        "schemaVersion": "1.0",
        "assessmentId": "ACP-1",
        "semanticVersion": "0.1.0-candidate",
        "algorithmVersion": "AV-SPARSE-0.1",
        "lifecycle": "PILOT",
        "productionApproved": False,
        "contentHash": content_hash,
        "authorId": AUTHOR,
        "reviewerId": REVIEWER,
        "approval": {
            "status": "NOT_APPROVED",
            "approvedBy": None,
            "approvedAt": None,
            "notes": (
                "Candidate ACP-1 for DRAFT/PILOT only. Sparse 100x32 expansion from "
                "single-dimension signed keys. Arabic is provisional unreviewed pilot text. "
                "Not production-approved."
            ),
        },
        "responseEncoding": {"A": 1, "B": -1},
        "weightModel": "sparse-candidate-expanded-to-dense-100x32",
        "sourcePath": "The Intro Questions/Minduel_ACP-1_Content_Pack_v0.1.json",
        "items": items,
        "consistencyPairs": consistency,
        "dimensions": d.get("dimensions", []),
    }

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(pack, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {OUT}")
    print(f"items={len(items)} pairs={len(consistency)} hash={content_hash}")


if __name__ == "__main__":
    main()
