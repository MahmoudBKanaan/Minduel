"""Repository integration checks for ACP-1 research package (tickets 2359–2362).

Structural only — does not execute statistical analyses or production approval.
"""

from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ACP1 = ROOT / "research" / "ACP-1"


def test_protocol_and_dictionary_exist() -> None:
    assert (ACP1 / "PROTOCOL.md").is_file()
    assert (ACP1 / "DATA_DICTIONARY.md").is_file()


def test_participant_schema_exists_and_forbids_sensitive_keys() -> None:
    schema_path = ACP1 / "schema" / "participant-data.schema.json"
    schema = json.loads(schema_path.read_text(encoding="utf-8"))
    props = schema["properties"]
    for key in (
        "email",
        "religion",
        "ethnicity",
        "disability",
        "latitude",
        "longitude",
        "health_status",
        "government_id",
    ):
        assert key not in props


def test_content_pack_validator_module_importable() -> None:
    import importlib.util

    path = ACP1 / "tools" / "content_pack_validator.py"
    assert path.is_file()
    spec = importlib.util.spec_from_file_location("acp1_content_pack_validator", path)
    assert spec and spec.loader
    module = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = module
    spec.loader.exec_module(module)
    assert hasattr(module, "validate_pack")
    assert module.ITEM_COUNT == 100
    assert module.DIMENSION_COUNT == 32


def test_golden_vector_generator_and_analysis_suite_present() -> None:
    assert (ACP1 / "tools" / "golden_vector_generator.py").is_file()
    analysis = ACP1 / "analysis"
    for name in (
        "descriptives.py",
        "item_psychometrics.py",
        "response_styles.py",
        "dif_equivalence.py",
        "fairness_proxy.py",
        "predictive_validation.py",
        "baseline_matching.py",
        "run_all.py",
        "ACP1_validation_notebook.py",
        "common.py",
    ):
        assert (analysis / name).is_file(), name


def test_fairness_limitations_and_signed_manifest_artefacts() -> None:
    assert (ACP1 / "FAIRNESS_LIMITATIONS.md").is_file()
    text = (ACP1 / "FAIRNESS_LIMITATIONS.md").read_text(encoding="utf-8")
    assert "Unavailable" in text or "unavailable" in text
    assert "gender" in text.lower() or "Gender" in text
    assert (ACP1 / "tools" / "signed_manifest.py").is_file()
    assert (ACP1 / "tools" / "item_quality_coefficients.py").is_file()
    assert (ACP1 / "schema" / "acp1-signed-manifest.schema.json").is_file()
    assert (ACP1 / "schema" / "item-quality-coefficients.schema.json").is_file()
