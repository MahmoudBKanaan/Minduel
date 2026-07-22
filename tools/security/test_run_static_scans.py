import importlib.util
from pathlib import Path

import pytest
import yaml

SPEC = importlib.util.spec_from_file_location("run_static_scans", Path(__file__).with_name("run_static_scans.py"))
MODULE = importlib.util.module_from_spec(SPEC)
assert SPEC.loader is not None
SPEC.loader.exec_module(MODULE)
ROOT = Path(__file__).resolve().parents[2]
PLAN = yaml.safe_load((ROOT / "config/security/static-scan-plan.yaml").read_text(encoding="utf-8"))


def images():
    return {name: "sha256:" + character * 64 for name, character in {
        "backend": "a", "admin-web": "b", "livekit": "c", "coturn": "d"
    }.items()}


def test_renders_every_scan_and_each_immutable_container_without_shell_strings(tmp_path):
    rendered = MODULE.commands(PLAN, tmp_path, images())
    identifiers = {identifier for identifier, _ in rendered}
    assert {"sast", "dependency", "secrets", "iac", "mobile-static"}.issubset(identifiers)
    assert {"container-backend", "container-admin-web", "container-livekit", "container-coturn"}.issubset(identifiers)
    assert all(isinstance(command, list) and command for _, command in rendered)
    assert all("{" not in part and "}" not in part for _, command in rendered for part in command)


def test_requires_complete_digest_pinned_container_set(tmp_path):
    with pytest.raises(ValueError):
        MODULE.commands(PLAN, tmp_path, {"backend": "latest"})
