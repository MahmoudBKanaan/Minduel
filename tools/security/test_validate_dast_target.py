import importlib.util
from pathlib import Path

import pytest

SPEC = importlib.util.spec_from_file_location("validate_dast_target", Path(__file__).with_name("validate_dast_target.py"))
MODULE = importlib.util.module_from_spec(SPEC)
assert SPEC.loader is not None
SPEC.loader.exec_module(MODULE)


def public(*_args, **_kwargs):
    return [(2, 1, 6, "", ("8.8.8.8", 443))]


def private(*_args, **_kwargs):
    return [(2, 1, 6, "", ("169.254.169.254", 443))]


def test_accepts_only_explicit_https_staging_target():
    result = MODULE.validate_target(
        "https://staging-api.minduel.example/v1", {"staging-api.minduel.example"}, "STAGING", public
    )
    assert result["host"] == "staging-api.minduel.example"


@pytest.mark.parametrize("target", [
    "http://staging-api.minduel.example", "https://user:pass@staging-api.minduel.example",
    "https://other.example", "https://production-api.minduel.example",
])
def test_rejects_unsafe_or_unapproved_targets(target):
    with pytest.raises(ValueError):
        MODULE.validate_target(target, {"staging-api.minduel.example"}, "STAGING", public)


def test_rejects_non_staging_and_non_public_resolution():
    with pytest.raises(ValueError):
        MODULE.validate_target("https://staging-api.minduel.example", {"staging-api.minduel.example"}, "PRODUCTION", public)
    with pytest.raises(ValueError):
        MODULE.validate_target("https://staging-api.minduel.example", {"staging-api.minduel.example"}, "STAGING", private)
