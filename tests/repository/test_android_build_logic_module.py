from pathlib import Path
import re
A=Path(__file__).resolve().parents[2]/"android";B=A/"build-logic"
def test_build_logic_applies_only_assigned_bootstrap_plugin():
 text=(B/"build.gradle.kts").read_text();block=text.split("}",1)[0]
 assert re.findall(r"`([^`]+)`",block)==["kotlin-dsl"]
 assert "| `:build-logic` (included build) | `kotlin-dsl`" in (A/"docs/module-map.md").read_text()
def test_build_logic_source_sets_and_plugin_registration_exist():
 assert (B/"src/main/kotlin/com/minduel/buildlogic/MinduelAndroidApplicationConventionPlugin.kt").is_file()
 assert (B/"src/test/kotlin/com/minduel/buildlogic/ConventionPluginRegistrationTest.kt").is_file()
 text=(B/"build.gradle.kts").read_text()
 assert 'id = "minduel.android.application"' in text
def test_settings_includes_build_logic_for_plugin_resolution():
 assert 'includeBuild("build-logic")' in (A/"settings.gradle.kts").read_text()

def test_app_build_foundation_files_and_dependencies_are_checked_in():
 build=(B/"build.gradle.kts").read_text(encoding="utf-8")
 for dependency in (
  "libs.android.gradle.plugin","libs.kotlin.gradle.plugin","libs.ksp.gradle.plugin",
  "libs.hilt.gradle.plugin","libs.detekt.gradle.plugin","libs.ktlint.gradle.plugin",
 ):
  assert f"implementation({dependency})" in build
 app_convention=(B/"src/main/kotlin/com/minduel/buildlogic/MinduelAndroidApplicationConventionPlugin.kt").read_text(encoding="utf-8")
 assert 'id = "minduel.android.application"' in build
 assert 'implementationClass = "com.minduel.buildlogic.MinduelAndroidApplicationConventionPlugin"' in build
 assert '"proguard-rules.pro"' in app_convention
 assert (A/"app/proguard-rules.pro").is_file()
 signing=(A/"signing.properties.example").read_text(encoding="utf-8")
 for key in (
  "MINDUEL_SIGNING_STORE_FILE","MINDUEL_SIGNING_STORE_PASSWORD",
  "MINDUEL_SIGNING_KEY_ALIAS","MINDUEL_SIGNING_KEY_PASSWORD",
 ):
  assert f"{key}=" in signing
 assert "replace-from-secret-manager" in signing
