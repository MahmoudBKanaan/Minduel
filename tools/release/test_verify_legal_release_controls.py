from pathlib import Path

from tools.release.verify_data_safety import validate as validate_data_safety
from tools.release.verify_production_safety_features import validate as validate_features


def test_data_safety_matches_inventory_and_approved_vendors():
    declaration = {
        "status": "APPROVED",
        "categories": ["Personal info", "App activity"],
        "approval": {"legal_privacy": "privacy-owner", "release_commit": "a" * 40},
    }
    inventory = {
        "data_safety_categories": [
            {"category": "Personal info", "processors": ["identity"]},
            {"category": "App activity", "processors": ["backend"]},
        ]
    }
    vendors = {
        "status": "APPROVED",
        "vendors": [
            {"key": "identity", "data_safety_categories": ["Personal info"]},
            {"key": "backend", "data_safety_categories": ["App activity"]},
        ],
    }
    assert validate_data_safety(declaration, inventory, vendors) == []


def test_data_safety_rejects_missing_category_vendor_and_approval():
    errors = validate_data_safety(
        {"status": "DRAFT", "categories": [], "approval": {}},
        {"data_safety_categories": [{"category": "Audio", "processors": ["media"]}]},
        {"status": "PENDING", "vendors": []},
    )
    assert any("missing categories" in error for error in errors)
    assert any("processor absent" in error for error in errors)
    assert any("not approved" in error for error in errors)


def test_production_features_require_flags_and_real_implementation_files(tmp_path: Path):
    evidence = tmp_path / "Feature.java"
    evidence.write_text("final class Feature {}", encoding="utf-8")
    features = {
        "build_flavor": "production",
        "features": {
            name: {"enabled": True, "evidence": evidence.name}
            for name in ("report", "block", "terms_acceptance", "adult_eligibility")
        },
    }
    environment = {
        "MINDUEL_FEATURE_REPORT_ENABLED": "true",
        "MINDUEL_FEATURE_BLOCK_ENABLED": "true",
        "MINDUEL_FEATURE_TERMS_ACCEPTANCE_ENABLED": "true",
        "MINDUEL_FEATURE_ADULT_ELIGIBILITY_ENABLED": "true",
    }
    assert validate_features(features, environment, tmp_path) == []


def test_production_features_fail_closed_when_disabled_or_missing(tmp_path: Path):
    manifest = {
        "build_flavor": "debug",
        "features": {
            name: {"enabled": False, "evidence": "missing"}
            for name in ("report", "block", "terms_acceptance", "adult_eligibility")
        },
    }
    errors = validate_features(manifest, {}, tmp_path)
    assert any("production build flavor" in error for error in errors)
    assert sum("disabled" in error for error in errors) == 4
    assert sum("does not enable" in error for error in errors) == 4
