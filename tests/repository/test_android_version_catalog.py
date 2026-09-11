from pathlib import Path
import tomllib
import re

P=Path(__file__).resolve().parents[2]
CATALOG=P/"android/gradle/libs.versions.toml"

def load():
 with CATALOG.open("rb") as stream:return tomllib.load(stream)

def test_every_non_compose_direct_dependency_has_exact_version_reference():
 data=load();versions=data["versions"]
 assert versions["composeBom"]=="2026.06.00"
 for alias,library in data["libraries"].items():
  module=library["module"]
  if module.startswith(("androidx.compose:", "androidx.compose.")) and module!="androidx.compose:compose-bom":
   assert "version" not in library
  else:
   assert library.get("version",{}).get("ref") in versions

def test_no_catalog_version_is_dynamic_or_a_range():
 for name,value in load()["versions"].items():
  assert re.fullmatch(r"\d+(?:\.\d+){1,2}(?:-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?",value),f"{name} is not exact: {value}"

def test_compose_bom_is_the_only_bom_and_matches_controlled_config():
 data=load();boms=[x for x in data["libraries"].values() if x["module"].endswith("-bom") or x["module"].endswith(":bom")]
 assert [x["module"] for x in boms]==["androidx.compose:compose-bom"]
 config=(P/"config/versions.yaml").read_text()
 assert 'compose_bom: "2026.06.00"' in config

def test_required_kb_dependency_families_are_present():
 modules={x["module"] for x in load()["libraries"].values()}
 for token in ("androidx.navigation3","androidx.room","androidx.datastore","androidx.work","androidx.credentials","com.google.dagger","io.livekit","com.squareup.retrofit2","com.squareup.okhttp3"):
  assert any(module.startswith(token) for module in modules)

def test_every_catalog_accessor_used_by_android_modules_resolves():
 data=load()
 available={alias.replace("-",".").replace("_",".") for alias in data["libraries"]}
 available|={"plugins."+alias.replace("-",".").replace("_",".") for alias in data["plugins"]}
 build_files=list((P/"android").glob("**/build.gradle.kts"))
 build_files.append(P/"tests/performance/android/macrobenchmark/build.gradle.kts")
 unresolved=[]
 for build_file in build_files:
  if "build" in build_file.relative_to(P).parts:
   continue
  text=build_file.read_text(encoding="utf-8")
  for accessor in re.findall(r"\blibs\.((?:[A-Za-z][A-Za-z0-9_]*\.?)+)",text):
   normalized=accessor.rstrip(".").replace("_",".")
   if normalized not in available:
    unresolved.append(f"{build_file.relative_to(P)}: libs.{accessor}")
 assert unresolved==[],f"Unresolved version-catalog accessors: {unresolved}"
