from pathlib import Path
import re

P=Path(__file__).resolve().parents[2]
BUILD=P/"android/build.gradle.kts"

def test_root_android_plugins_are_exactly_pinned_and_not_applied():
 text=BUILD.read_text(encoding="utf-8")
 expected={
  "com.android.application":"9.3.0",
  "com.android.library":"9.3.0",
  "org.jetbrains.kotlin.android":"2.4.10",
  "org.jetbrains.kotlin.plugin.compose":"2.4.10",
  "com.google.devtools.ksp":"2.3.9",
  "com.google.dagger.hilt.android":"2.59.2",
 }
 actual=dict(re.findall(r'id\("([^"]+)"\) version "([^"]+)" apply false',text))
 assert actual==expected
 assert text.count("apply false")==len(expected)

def test_ksp_and_hilt_are_in_controlled_version_baseline():
 versions=(P/"config/versions.yaml").read_text()
 assert 'ksp: "2.3.9"' in versions
 assert 'hilt: "2.59.2"' in versions

