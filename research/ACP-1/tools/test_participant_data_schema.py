"""Unit tests for ACP-1 participant-data.schema.json and research docs (tickets 2359–2361)."""

from __future__ import annotations

import json
import re
from pathlib import Path

import pytest

RESEARCH_ROOT = Path(__file__).resolve().parents[1]
SCHEMA_PATH = RESEARCH_ROOT / "schema" / "participant-data.schema.json"
PROTOCOL_PATH = RESEARCH_ROOT / "PROTOCOL.md"
DICTIONARY_PATH = RESEARCH_ROOT / "DATA_DICTIONARY.md"


def _load_schema() -> dict:
    return json.loads(SCHEMA_PATH.read_text(encoding="utf-8"))


def _minimal_participant(**overrides: object) -> dict:
    base = {
        "schema_version": "1.0",
        "study_id": "ACP-1-VAL",
        "protocol_version": "0.1",
        "consent_version_id": "consent-pilot-2026-07",
        "consent_accepted_at": "2026-07-26T12:00:00Z",
        "research_opt_in": True,
        "research_participant_id": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
        "language": "en",
        "adult_eligible": True,
        "assessment_id": "ACP-1",
        "assessment_version": "0.1-candidate",
        "session_id": "ffffffff-1111-2222-3333-444444444444",
        "session_started_at": "2026-07-26T12:05:00Z",
        "completion_status": "in_progress",
        "items_answered_count": 1,
        "responses": [
            {
                "item_id": "ACP1-ITM-001",
                "ordinal": 1,
                "answer_label": "A",
                "answer_value": 1,
                "answered_at": "2026-07-26T12:06:00Z",
            }
        ],
    }
    base.update(overrides)
    return base


def test_protocol_document_exists_with_required_sections() -> None:
    text = PROTOCOL_PATH.read_text(encoding="utf-8")
    for heading in (
        "product-purpose hypothesis",
        "Populations",
        "English",
        "Arabic",
        "Inclusion",
        "Consent",
        "Sample-size",
        "Analysis plan",
        "Stop rules",
        "Privacy",
    ):
        assert re.search(heading, text, re.IGNORECASE), f"missing section covering {heading!r}"


def test_data_dictionary_lists_fields_purpose_coding_sensitivity_retention_access() -> None:
    text = DICTIONARY_PATH.read_text(encoding="utf-8")
    for token in (
        "Purpose",
        "coding",
        "Sensitivity",
        "Retention",
        "Access",
        "research_participant_id",
        "Prohibited",
        "health",
        "religion",
        "ethnicity",
        "disability",
        "exact location",
    ):
        assert re.search(token, text, re.IGNORECASE), f"dictionary missing {token!r}"


def test_schema_file_is_valid_json_object() -> None:
    schema = _load_schema()
    assert schema["$schema"].startswith("https://json-schema.org/")
    assert schema["type"] == "object"
    assert schema.get("additionalProperties") is False


def test_schema_excludes_sensitive_and_direct_identifier_properties() -> None:
    schema = _load_schema()
    props = set(schema.get("properties", {}))
    forbidden = {
        "email",
        "phone",
        "legal_name",
        "full_name",
        "government_id",
        "street_address",
        "gps",
        "latitude",
        "longitude",
        "health_status",
        "diagnosis",
        "religion",
        "ethnicity",
        "race",
        "disability",
        "gender",
        "sex",
        "audio_recording_url",
        "asr_transcript",
    }
    assert props.isdisjoint(forbidden)
    # explicit not.anyOf required keys
    not_block = schema.get("not", {})
    required_names = set()
    for clause in not_block.get("anyOf", []):
        required_names.update(clause.get("required", []))
    assert forbidden.issubset(required_names)


def test_schema_language_enum_en_ar_only() -> None:
    schema = _load_schema()
    assert schema["properties"]["language"]["enum"] == ["en", "ar"]


def test_schema_vector_is_32_dimensions() -> None:
    schema = _load_schema()
    vector = schema["properties"]["vector"]
    assert vector["minItems"] == 32
    assert vector["maxItems"] == 32


@pytest.mark.parametrize(
    "forbidden_key",
    ["email", "religion", "ethnicity", "disability", "latitude", "health_status"],
)
def test_instance_with_forbidden_key_fails_additional_properties(forbidden_key: str) -> None:
    """Without jsonschema lib, enforce additionalProperties:false contract structurally."""
    schema = _load_schema()
    assert schema["additionalProperties"] is False
    allowed = set(schema["properties"])
    assert forbidden_key not in allowed


def test_minimal_participant_keys_are_schema_required_subset() -> None:
    schema = _load_schema()
    required = set(schema["required"])
    participant = _minimal_participant()
    assert required.issubset(participant.keys())


def test_jsonschema_validation_when_library_available() -> None:
    jsonschema = pytest.importorskip("jsonschema")
    schema = _load_schema()
    Validator = jsonschema.Draft202012Validator
    # format checker optional
    validator = Validator(schema)
    participant = _minimal_participant()
    errors = sorted(validator.iter_errors(participant), key=lambda e: e.path)
    assert errors == [], [e.message for e in errors]

    bad = dict(participant)
    bad["email"] = "user@example.com"
    assert list(validator.iter_errors(bad)), "email must be rejected"

    clinical = dict(participant)
    clinical["religion"] = "x"
    assert list(validator.iter_errors(clinical)), "religion must be rejected"
