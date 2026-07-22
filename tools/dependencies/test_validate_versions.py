from copy import deepcopy
from pathlib import Path
import importlib.util
HERE=Path(__file__).parent;SPEC=importlib.util.spec_from_file_location("validator",HERE/"validate_versions.py");V=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(V)
BASE={"versions":{"node":"24.18.0","pnpm":"11.4.0","react":"19.2.7","postgresql":"18.4","redis":"8.8","gradle":"9.5.1"},"approved_patches":[]}
def approved(config=None): return V.approved_versions(BASE if config is None else config)
def test_valid_exact_package_versions_pass(tmp_path):
 p=tmp_path/"package.json";p.write_text('{"engines":{"node":"24.18.0"},"packageManager":"pnpm@11.4.0","dependencies":{"react":"19.2.7"}}')
 assert V.validate_manifest(p,approved())==[]
def test_dynamic_versions_are_rejected(tmp_path):
 for value in ("+","latest","1.0-SNAPSHOT","^19.2.7","~19.2.7",">=19"):
  p=tmp_path/"package.json";p.write_text('{"dependencies":{"react":"'+value+'"}}')
  assert V.validate_manifest(p,approved())
def test_unapproved_exact_version_is_rejected(tmp_path):
 p=tmp_path/"package.json";p.write_text('{"dependencies":{"react":"19.2.8"}}')
 assert any("not approved" in x for x in V.validate_manifest(p,approved()))
def test_unpinned_and_latest_container_tags_are_rejected(tmp_path):
 p=tmp_path/"docker-compose.yaml"
 for image in ("postgres","postgres:latest","redis:8.+"):
  p.write_text("services:\n  db:\n    image: "+image+"\n")
  assert V.validate_manifest(p,approved())
def test_approved_patch_requires_documentation_and_passes_when_exact(tmp_path):
 config=deepcopy(BASE);config["approved_patches"]=[{"component":"react","version":"19.2.8","adr":"ADR-100","approver_identity":"release@example.invalid","reason":"security patch"}]
 p=tmp_path/"package.json";p.write_text('{"dependencies":{"react":"19.2.8"}}')
 assert V.validate_manifest(p,approved(config))==[]
def test_malformed_patch_approval_is_rejected():
 config=deepcopy(BASE);config["approved_patches"]=[{"component":"react","version":"19.2.8"}]
 try: V.approved_versions(config)
 except ValueError: pass
 else: raise AssertionError("malformed approval accepted")

