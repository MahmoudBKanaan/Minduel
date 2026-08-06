from pathlib import Path
import re


ROOT = Path(__file__).resolve().parents[2]
OPENAPI = ROOT / "contracts" / "openapi" / "minduel-v1.yaml"
TRACEABILITY = ROOT / "docs" / "engineering" / "participant-rest-traceability.md"


def test_every_participant_openapi_operation_has_exactly_one_traceability_row():
    operations = re.findall(r"^\s+operationId:\s*([A-Za-z0-9_]+)\s*$", OPENAPI.read_text(encoding="utf-8"), re.M)
    document = TRACEABILITY.read_text(encoding="utf-8")
    rows = [row for row in re.findall(r"^\| ([A-Za-z0-9_]+) \|", document, re.M) if row != "Operation"]
    assert len(operations) == 37
    assert sorted(rows) == sorted(operations)
    assert len(rows) == len(set(rows))


def test_every_traceability_row_names_evidence_smoke_request_and_honest_state():
    document = TRACEABILITY.read_text(encoding="utf-8")
    rows = [
        line
        for line in document.splitlines()
        if re.match(r"^\| [A-Za-z0-9_]+ \|", line) and not line.startswith("| Operation |")
    ]
    for row in rows:
        columns = [column.strip() for column in row.strip("|").split("|")]
        assert len(columns) == 7
        assert "Test" in columns[4]
        assert re.match(r"`(GET|POST|PUT|PATCH|DELETE) /", columns[5])
        assert columns[6] in {"wired", "blocked"}
