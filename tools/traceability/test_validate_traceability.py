from pathlib import Path
import importlib.util

MODULE_PATH = Path(__file__).with_name("validate_traceability.py")
SPEC = importlib.util.spec_from_file_location("validate_traceability", MODULE_PATH)
VALIDATOR = importlib.util.module_from_spec(SPEC)
assert SPEC.loader is not None
SPEC.loader.exec_module(VALIDATOR)


def record(identifier="D-001", **overrides):
    value = {
        "id": identifier,
        "title": "Product identity",
        "owner": "Architecture Council",
        "implementation_path": "minduel/product/identity.py",
        "test_ids": ["TEST-D-001"],
        "release_status": "implemented",
        "release_scope": False,
    }
    value.update(overrides)
    return value


def validate(*rows):
    return VALIDATOR.validate_register({"requirements": list(rows)})


def test_duplicate_ids_fail():
    errors = validate(record(), record())
    assert "duplicate ID: D-001" in errors


def test_missing_implementation_path_fails():
    errors = validate(record(implementation_path=""))
    assert "D-001: missing implementation path" in errors


def test_missing_tests_fail():
    errors = validate(record(test_ids=[]))
    assert "D-001: missing tests" in errors


def test_unknown_id_fails():
    errors = validate(record(identifier="FR-061"))
    assert "FR-061: unknown ID" in errors


def test_invalid_status_fails():
    errors = validate(record(release_status="almost-done"))
    assert "D-001: invalid status: 'almost-done'" in errors


def test_release_scope_without_evidence_fails():
    errors = validate(record(release_scope=True))
    assert "D-001: release-scope row has no evidence" in errors


def test_valid_traceability_record_passes():
    assert validate(record(release_scope=True, evidence=["EV-D-001"])) == []


def test_main_returns_exit_code_one_for_invalid_yaml_record(tmp_path):
    if VALIDATOR.yaml is None:
        return
    register = tmp_path / "requirements.yaml"
    register.write_text(
        'requirements:\n  - id: "D-001"\n    implementation_path: ""\n'
        '    test_ids: []\n    release_status: "invalid"\n',
        encoding="utf-8",
    )
    assert VALIDATOR.main([str(register)]) == 1

