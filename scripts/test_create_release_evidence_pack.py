import importlib.util
import json
from pathlib import Path

import pytest
import yaml


SCRIPT = Path(__file__).with_name("create-release-evidence-pack.py")
SPEC = importlib.util.spec_from_file_location("create_release_evidence_pack", SCRIPT)
MODULE = importlib.util.module_from_spec(SPEC)
assert SPEC.loader
SPEC.loader.exec_module(MODULE)

COMMIT = "a" * 40
DIGEST = "sha256:" + ("b" * 64)


def source_tree(root: Path) -> None:
    (root / "gates").mkdir(exist_ok=True)
    release = {
        "releaseId": "release-123",
        "gitTag": "v1.2.3",
        "commit": COMMIT,
        "androidAabDigest": DIGEST,
        "containerDigests": {"backend": DIGEST},
    }
    (root / "release-manifest.json").write_text(json.dumps(release), encoding="utf-8")
    gates = {"gates": [{"id": "security", "evidence_paths": ["gates/security.yaml"]}]}
    (root / "gates.yaml").write_text(yaml.safe_dump(gates), encoding="utf-8")
    (root / "gates/security.yaml").write_text("status: PASS\n", encoding="utf-8")


def test_assembles_normalised_content_addressed_immutable_pack(tmp_path: Path):
    source = tmp_path / "source"
    source.mkdir()
    source_tree(source)
    output = tmp_path / "pack"
    manifest_path = MODULE.assemble(source, output, "release-123", COMMIT, "v1.2.3")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    assert {row["path"] for row in manifest["files"]} == {
        "release-manifest.json",
        "gates.yaml",
        "gates/security.yaml",
    }
    assert manifest["artifactDigests"] == {"androidAab": DIGEST, "backend": DIGEST}
    assert all(row["sha256"].startswith("sha256:") for row in manifest["files"])


def test_rejects_missing_mandatory_evidence_and_existing_output(tmp_path: Path):
    source = tmp_path / "source"
    source.mkdir()
    source_tree(source)
    (source / "gates/security.yaml").unlink()
    with pytest.raises(ValueError, match="mandatory evidence"):
        MODULE.assemble(source, tmp_path / "pack", "release-123", COMMIT, "v1.2.3")

    source_tree(source)
    output = tmp_path / "existing"
    output.mkdir()
    with pytest.raises(ValueError, match="already exists"):
        MODULE.assemble(source, output, "release-123", COMMIT, "v1.2.3")


def test_rejects_symlinked_evidence(tmp_path: Path):
    source = tmp_path / "source"
    source.mkdir()
    source_tree(source)
    target = source / "real.yaml"
    target.write_text("status: PASS\n", encoding="utf-8")
    (source / "gates/security.yaml").unlink()
    try:
        (source / "gates/security.yaml").symlink_to(target)
    except OSError:
        pytest.skip("symlinks are unavailable")
    with pytest.raises(ValueError, match="symbolic links"):
        MODULE.assemble(source, tmp_path / "pack", "release-123", COMMIT, "v1.2.3")
