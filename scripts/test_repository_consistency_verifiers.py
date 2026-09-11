import importlib.util
import json
from pathlib import Path

import yaml


HERE = Path(__file__).parent


def load(filename: str):
    spec = importlib.util.spec_from_file_location(filename.replace("-", "_"), HERE / filename)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader
    spec.loader.exec_module(module)
    return module


OWNERSHIP = load("verify-database-ownership.py")
SCREENS = load("verify-screen-catalogue.py")
VERSIONS = load("verify-algorithm-versions.py")
BILINGUAL = load("verify-bilingual-content.py")
PRIVACY = load("verify-privacy-inventory.py")


def test_database_ownership_rejects_cross_module_repository(tmp_path: Path):
    migration = tmp_path / "backend/identity/src/main/resources/db/migration/V001__account.sql"
    migration.parent.mkdir(parents=True)
    migration.write_text("CREATE TABLE minduel.account (id uuid PRIMARY KEY);", encoding="utf-8")
    repository = tmp_path / "backend/profile/src/main/java/ProfileRepository.java"
    repository.parent.mkdir(parents=True)
    repository.write_text('class ProfileRepository { String sql = "minduel.account"; }', encoding="utf-8")
    assert OWNERSHIP.verify(tmp_path) == [
        "cross-module repository ownership: profile -> account (owner identity)"
    ]


def test_screen_catalogue_requires_all_27_surfaces(tmp_path: Path):
    screens = []
    for number in range(1, 28):
        screen_id = f"S-{number:02d}"
        fields = {}
        for field in SCREENS.REQUIRED_FIELDS:
            path = Path("screens") / f"{screen_id}-{field}.txt"
            target = tmp_path / path
            target.parent.mkdir(exist_ok=True)
            target.write_text(field, encoding="utf-8")
            fields[field] = path.as_posix()
        screens.append({"id": screen_id, **fields})
    catalogue = tmp_path / "catalogue.yaml"
    catalogue.write_text(yaml.safe_dump({"screens": screens}), encoding="utf-8")
    assert SCREENS.verify(tmp_path, catalogue) == []
    screens.pop()
    catalogue.write_text(yaml.safe_dump({"screens": screens}), encoding="utf-8")
    assert SCREENS.verify(tmp_path, catalogue) == ["screen catalogue entry missing: S-27"]


def test_algorithm_versions_require_columns_mappings_and_immutability(tmp_path: Path):
    migration = tmp_path / "backend/battle/src/main/resources/db/migration/V001__battle.sql"
    source = tmp_path / "backend/battle/src/main/java/BattleEntity.java"
    migration.parent.mkdir(parents=True)
    source.parent.mkdir(parents=True)
    columns = list(VERSIONS.REQUIRED_COLUMNS.values())
    migration.write_text(
        "\n".join(
            [f"{column} varchar(40) not null;" for column in columns]
            + [f"new.{column} is distinct from old.{column}" for column in columns]
        ),
        encoding="utf-8",
    )
    source.write_text("\n".join(f'@Column(name = "{column}")' for column in columns), encoding="utf-8")
    assert VERSIONS.verify(tmp_path) == []
    source.write_text("", encoding="utf-8")
    assert any("persistence mapping missing" in error for error in VERSIONS.verify(tmp_path))


def test_bilingual_content_requires_key_parity_and_approval(tmp_path: Path):
    (tmp_path / "content").mkdir()
    pairs = []
    for name in BILINGUAL.REQUIRED_CLASSES:
        en, ar = f"content/{name}-en.json", f"content/{name}-ar.json"
        if name == "question":
            rows = [
                {
                    "stableKey": f"q-{index}",
                    "eligible": True,
                    "sourceRef": "synthetic-test",
                    "licenceRef": "CC0-1.0",
                }
                for index in range(10)
            ]
            (tmp_path / en).write_text(json.dumps({"questions": rows}), encoding="utf-8")
            (tmp_path / ar).write_text(json.dumps({"questions": rows}), encoding="utf-8")
        else:
            (tmp_path / en).write_text('{"title":"English"}', encoding="utf-8")
            (tmp_path / ar).write_text('{"title":"Arabic"}', encoding="utf-8")
        pairs.append({"name": name, "pairs": [{"key": name, "en": en, "ar": ar, "review_status": "APPROVED", "reviewer": "reviewer"}]})
    manifest = tmp_path / "bilingual.yaml"
    manifest.write_text(yaml.safe_dump({"status": "READY", "content_classes": pairs}), encoding="utf-8")
    assert BILINGUAL.verify(tmp_path, manifest) == []


def test_privacy_inventory_detects_column_event_and_vendor_drift(tmp_path: Path):
    migration = tmp_path / "backend/identity/src/main/resources/db/migration/V001__account.sql"
    migration.parent.mkdir(parents=True)
    migration.write_text("CREATE TABLE minduel.account (\n id uuid PRIMARY KEY,\n alias varchar(20)\n);", encoding="utf-8")
    event = tmp_path / "contracts/websocket/events/account.schema.json"
    event.parent.mkdir(parents=True)
    event.write_text(json.dumps({"properties": {"accountId": {"type": "string"}}}), encoding="utf-8")
    inventory = tmp_path / "inventory.yaml"
    inventory.write_text(
        yaml.safe_dump({
            "technical_assets": {"database_columns": ["account.id"], "event_fields": [], "log_fields": [], "metric_labels": []},
            "data_safety_categories": [{"category": "Personal info", "processors": ["missing-vendor"]}],
        }),
        encoding="utf-8",
    )
    vendors = tmp_path / "vendors.yaml"
    vendors.write_text(yaml.safe_dump({"vendors": []}), encoding="utf-8")
    errors = PRIVACY.verify(tmp_path, inventory, vendors)
    assert any("database column absent" in error for error in errors)
    assert any("event field absent" in error for error in errors)
    assert any("processor absent" in error for error in errors)
