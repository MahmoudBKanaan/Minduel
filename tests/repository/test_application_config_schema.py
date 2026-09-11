import json
import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SCHEMA_PATH = ROOT / "config/application-config.schema.json"


def schema():
    return json.loads(SCHEMA_PATH.read_text(encoding="utf-8"))


def test_application_environment_schema_is_closed_and_annotated():
    document = schema()
    assert document["$schema"].endswith("2020-12/schema")
    assert document["additionalProperties"] is False
    for name, definition in document["properties"].items():
        assert re.fullmatch(r"[A-Z][A-Z0-9_]+", name)
        assert "type" in definition
        assert isinstance(definition["x-secret"], bool)
        assert definition["x-default-policy"]
        assert isinstance(definition["x-restart-required"], bool)
        assert any(key in definition for key in ("enum", "pattern", "format", "minLength"))


def test_all_declared_application_and_compose_variables_are_catalogued():
    properties = set(schema()["properties"])
    sources = [
        *ROOT.glob("backend/application/src/main/resources/application*.yaml"),
        ROOT / "infrastructure/compose/compose.yaml",
        ROOT / "infrastructure/compose/.env.local.example",
    ]
    declared = set()
    for source in sources:
        text = source.read_text(encoding="utf-8")
        declared.update(re.findall(r"\$\{([A-Z][A-Z0-9_]*)", text))
        if source.name == ".env.local.example":
            declared.update(re.findall(r"(?m)^([A-Z][A-Z0-9_]*)=", text))
    assert declared <= properties


def test_production_secrets_have_no_literal_defaults():
    document = schema()
    for definition in document["properties"].values():
        if definition["x-secret"] and "local" not in definition["x-default-policy"]:
            assert "default" not in definition
    production_required = set(document["allOf"][0]["then"]["required"])
    assert {"MINDUEL_AUTH_SIGNING_KEY", "MINDUEL_LIVEKIT_SECRET", "MINDUEL_KMS_KEY_ID"} <= production_required


def test_flyway_is_the_only_schema_authority_and_hibernate_only_validates():
    config = (ROOT / "backend/application/src/main/resources/application.yaml").read_text(encoding="utf-8")
    assert "locations: classpath:db/migration" in config
    assert "validate-on-migrate: true" in config
    assert "out-of-order: false" in config
    assert "clean-disabled: true" in config
    assert "generate-ddl: false" in config
    assert "ddl-auto: validate" in config
    assert "ddl-auto: create" not in config
    assert "ddl-auto: update" not in config
