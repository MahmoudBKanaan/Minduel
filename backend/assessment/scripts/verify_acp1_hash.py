#!/usr/bin/env python3
import hashlib
import json
from pathlib import Path

p = Path(__file__).resolve().parents[1] / "src/main/resources/content/acp-1-candidate.json"
pack = json.loads(p.read_text(encoding="utf-8"))


def sha(s: str) -> str:
    return hashlib.sha256(s.encode("utf-8")).hexdigest()


lines = [
    pack["assessmentId"],
    pack["semanticVersion"],
    pack["algorithmVersion"],
    pack["lifecycle"].upper(),
    pack["authorId"],
    pack["reviewerId"],
]
for it in sorted(pack["items"], key=lambda x: x["ordinal"]):
    w = ",".join(f"{x:.6f}" for x in it["weights"])
    en = it["localisations"]["en"]
    ar = it["localisations"]["ar"]
    lines.append(
        f"{it['stableKey']}|{it['ordinal']}|{int(it['reverseKey'])}|{it['itemQuality']:.5f}|{w}"
        f"|en:{en['wording']}|{en['optionA']}|{en['optionB']}"
        f"|ar:{ar['wording']}|{ar['optionA']}|{ar['optionB']}"
    )
for pr in pack["consistencyPairs"]:
    lines.append(
        f"{pr['firstStableKey']}|{pr['secondStableKey']}|{pr['relation']}|{pr['weight']:.5f}"
    )
body = "\n".join(lines)
h = sha(body)
print("stored", pack["contentHash"])
print("recomp", h)
print("match", h == pack["contentHash"])
print("items", len(pack["items"]))
