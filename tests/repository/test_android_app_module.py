from pathlib import Path
import re

A=Path(__file__).resolve().parents[2]/"android"
APP=A/"app"

def test_app_applies_only_assigned_convention_plugin():
 build=(APP/"build.gradle.kts").read_text()
 plugins=re.findall(r'id\("([^"]+)"\)',build.split("dependencies",1)[0])
 assert plugins==["minduel.android.application", "org.jetbrains.kotlin.plugin.serialization"]
 module_map=(A/"docs/module-map.md").read_text()
 assert "| `:app` | `minduel.android.application` |" in module_map

def test_app_has_required_source_sets_and_manifest():
 for source_set in ("src/main","src/test","src/androidTest"):
  assert (APP/source_set).is_dir()
 assert (APP/"src/main/AndroidManifest.xml").is_file()
 assert (APP/"src/main/kotlin/com/minduel/app/MinduelApplication.kt").is_file()
 assert (APP/"src/main/kotlin/com/minduel/app/MainActivity.kt").is_file()

def test_app_uses_catalog_and_project_dependencies_without_inline_versions():
 text=(APP/"build.gradle.kts").read_text()
 assert "platform(libs.androidx.compose.bom)" in text
 assert not re.search(r'implementation\("[^"]+:[^"]+:[^"]+"\)',text)
 assert "ksp(libs.hilt.compiler)" in text
