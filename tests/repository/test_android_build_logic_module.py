from pathlib import Path
import re
A=Path(__file__).resolve().parents[2]/"android";B=A/"build-logic"
def test_build_logic_applies_only_assigned_bootstrap_plugin():
 text=(B/"build.gradle.kts").read_text();block=text.split("}",1)[0]
 assert re.findall(r"`([^`]+)`",block)==["kotlin-dsl"]
 assert "|`:build-logic` (included build) | `kotlin-dsl`" in (A/"docs/module-map.md").read_text()
def test_build_logic_source_sets_and_plugin_registration_exist():
 assert (B/"src/main/kotlin/com/minduel/buildlogic/MinduelAndroidApplicationConventionPlugin.kt").is_file()
 assert (B/"src/test/kotlin/com/minduel/buildlogic/ConventionPluginRegistrationTest.kt").is_file()
 text=(B/"build.gradle.kts").read_text()
 assert 'id = "minduel.android.application"' in text
def test_settings_includes_build_logic_for_plugin_resolution():
 assert 'includeBuild("build-logic")' in (A/"settings.gradle.kts").read_text()

