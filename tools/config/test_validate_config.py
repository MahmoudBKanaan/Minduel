import json
from pathlib import Path

from tools.config.validate_config import ROOT, read_environment, validate


SCHEMA = json.loads((ROOT / "config/application-config.schema.json").read_text(encoding="utf-8"))


def errors(values, environment="production", name="production.env.template"):
    return validate(values, environment, Path(name), SCHEMA)


def test_rejects_unknown_missing_invalid_url_and_unsafe_flags():
    values = {"SPRING_PROFILES_ACTIVE": "production", "UNKNOWN": "x", "MINDUEL_MEDIA_RECORDING_ENABLED": "true", "OTEL_EXPORTER_OTLP_ENDPOINT": "http://user:pass@example.com"}
    result = errors(values)
    assert any("unknown variable" in item for item in result)
    assert any("missing production value" in item for item in result)
    assert any("safe absolute" in item or "HTTPS" in item for item in result)
    assert any("recording" in item for item in result)


def test_rejects_literal_secret_in_non_secret_file():
    result = errors({"SPRING_PROFILES_ACTIVE": "production", "MINDUEL_DATABASE_PASSWORD": "literal-secret-value"})
    assert any("literal value" in item for item in result)


def test_all_controlled_templates_validate():
    for environment in ("dev", "staging", "production"):
        path = ROOT / f"config/environments/{environment}.env.template"
        values, parse_errors = read_environment(path)
        assert parse_errors == []
        assert validate(values, environment, path, SCHEMA) == []
