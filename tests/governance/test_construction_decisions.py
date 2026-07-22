import hashlib
import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
KB = ROOT / "docs/knowledge-base/Minduel_KB_V2.0.md"
ACCEPTANCE = ROOT / "CONSTRUCTION_MANUAL_ACCEPTANCE.md"


def decision_rows(text: str) -> dict[str, str]:
    return {
        decision_id: outcome.strip()
        for decision_id, outcome in re.findall(
            r"^\|\s*(D-\d{3})\s*\|[^|]+\|\s*(.*?)\s*\|$", text, re.MULTILINE
        )
    }


def test_all_fixed_decisions_are_complete_and_verbatim():
    kb_decisions = decision_rows(KB.read_text(encoding="utf-8"))
    accepted_decisions = decision_rows(ACCEPTANCE.read_text(encoding="utf-8"))
    expected_ids = {f"D-{number:03d}" for number in range(1, 41)}

    assert set(kb_decisions) == expected_ids
    assert accepted_decisions == kb_decisions


def test_hard_product_boundaries_remain_fixed():
    decisions = decision_rows(ACCEPTANCE.read_text(encoding="utf-8"))

    assert "No AI model, ASR service or generated answer key" in decisions["D-010"]
    assert "server owns queue membership" in decisions["D-017"]
    assert "Calls are not recorded" in decisions["D-019"]
    assert "English and Arabic" in decisions["D-004"]
    assert "adults aged 18 or older" in decisions["D-003"]
    assert "Video, group rooms, direct messaging, minors" in decisions["D-040"]


def test_controlled_knowledge_base_checksum_is_current():
    sums = (ROOT / "docs/knowledge-base/SHA256SUMS.txt").read_text(encoding="utf-8")
    expected = re.search(r"^([0-9a-f]{64})\s+\*?Minduel_KB_V2\.0\.md$", sums, re.MULTILINE)

    assert expected is not None
    assert hashlib.sha256(KB.read_bytes()).hexdigest() == expected.group(1)


def test_commercial_release_remains_fail_closed_without_evidence():
    release_gates = (ROOT / "docs/release/release-gates.yaml").read_text(encoding="utf-8")

    assert 'overall_status: "NOT_READY"' in release_gates
    assert "evidence_paths: []" in release_gates
    assert "approver_identities: []" in release_gates
