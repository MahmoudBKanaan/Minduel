import importlib.util
from pathlib import Path

import pytest


HERE = Path(__file__).parent
SPEC = importlib.util.spec_from_file_location("release_manifest", HERE / "create_release_manifest.py")
MODULE = importlib.util.module_from_spec(SPEC)
assert SPEC.loader
SPEC.loader.exec_module(MODULE)


def test_product_versions_are_complete_locked_and_nonempty():
    versions = MODULE.load_product_versions(
        Path(__file__).resolve().parents[2] / "config/release/product-versions.yaml"
    )
    assert set(versions) == MODULE.REQUIRED_PRODUCT_VERSIONS
    assert versions["scoring"] == "peer-v1"


def test_feature_manifest_records_initial_launch_controls_as_disabled():
    flags = MODULE.load_feature_flags(
        Path(__file__).resolve().parents[2] / "config/release/production-features.yaml",
        Path(__file__).resolve().parents[2] / "config/kill-switches.yaml",
    )
    assert flags["publicRegistration"] is False
    assert flags["liveMatching"] is False
    assert flags["killSwitch.RANDOM_MATCHING"] is False


def test_image_digest_requires_immutable_sha256_reference():
    digest = "sha256:" + ("a" * 64)
    assert MODULE.image_digest(f"registry.invalid/backend@{digest}") == digest
    with pytest.raises(ValueError):
        MODULE.image_digest("registry.invalid/backend:latest")


def test_manifest_file_is_create_once(tmp_path: Path):
    output = tmp_path / "release-manifest.json"
    MODULE.write_manifest(output, {"schemaVersion": "1.0"})
    with pytest.raises(FileExistsError):
        MODULE.write_manifest(output, {"schemaVersion": "2.0"})
