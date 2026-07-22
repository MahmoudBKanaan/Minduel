from pathlib import Path
import importlib.util
import pytest

HERE=Path(__file__).parent
SPEC=importlib.util.spec_from_file_location("validator",HERE/"validate_versions.py")
V=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(V)
FIXTURES=HERE/"fixtures/dynamic"
VERSIONS=Path(__file__).resolve().parents[2]/"config/versions.yaml"

@pytest.fixture(scope="module")
def approved():
 return V.approved_versions(V.load_yaml(VERSIONS))

@pytest.mark.parametrize("name",["pom.xml","build.gradle.kts","package.json","Dockerfile","main.tf"])
def test_dynamic_ecosystem_fixture_is_rejected(name,approved):
 errors=V.validate_manifest(FIXTURES/name,approved)
 assert errors,f"{name} dynamic version was accepted"

def test_fixture_directory_is_discovered_as_five_manifests():
 assert {p.name for p in V.find_manifests([FIXTURES])}=={"pom.xml","build.gradle.kts","package.json","Dockerfile","main.tf"}

def test_cli_returns_one_for_dynamic_fixture_directory():
 assert V.main(["--versions",str(VERSIONS),str(FIXTURES)])==1

