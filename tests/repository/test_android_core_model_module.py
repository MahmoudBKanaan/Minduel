from pathlib import Path
import re
A=Path(__file__).resolve().parents[2]/"android";M=A/"core-model"
def test_core_model_applies_only_assigned_convention():
 b=(M/"build.gradle.kts").read_text();assert re.findall(r'id\("([^"]+)"\)',b.split("dependencies",1)[0])==["minduel.kotlin.library"]
 assert "| `:core:model` | `minduel.kotlin.library` |" in (A/"docs/module-map.md").read_text()
def test_logical_module_maps_to_physical_directory(): assert 'project(":core:model").projectDir = file("core-model")' in (A/"settings.gradle.kts").read_text()
def test_jvm_source_sets_only():
 assert (M/"src/main/kotlin/com/minduel/core/model/Identifiers.kt").is_file() and (M/"src/test/kotlin/com/minduel/core/model/IdentifiersTest.kt").is_file()
 assert not (M/"src/androidTest").exists()
