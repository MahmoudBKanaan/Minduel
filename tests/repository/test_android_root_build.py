from pathlib import Path
import re

P=Path(__file__).resolve().parents[2]
BUILD=P/"android/build.gradle.kts"

def test_root_android_plugins_are_exactly_pinned_and_not_applied():
 text=BUILD.read_text(encoding="utf-8")
 expected={
  "com.android.application":"9.3.0",
  "com.android.library":"9.3.0",
  "com.android.test":"9.3.0",
  "org.jetbrains.kotlin.plugin.compose":"2.4.10",
  "org.jetbrains.kotlin.plugin.serialization":"2.4.10",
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

def test_root_build_exposes_the_canonical_local_review_apk_task():
 text=BUILD.read_text(encoding="utf-8")
 assert 'tasks.register("assembleLocalReviewDebug")' in text
 assert 'dependsOn(":app:assembleProductionStandardLayoutLocalReview")' in text

def test_checked_in_coverage_script_is_applied_to_android_modules():
 root=BUILD.read_text(encoding="utf-8")
 coverage=P/"android/gradle/minduel-coverage.gradle.kts"
 policy=(P/"config/coverage/android-coverage.yaml").read_text(encoding="utf-8")
 assert coverage.is_file()
 assert 'apply(from = rootProject.file("gradle/minduel-coverage.gradle.kts"))' in root
 text=coverage.read_text(encoding="utf-8")
 for control in (
  'JacocoCoverageVerification','JacocoReport','"0.85".toBigDecimal()',
  '"0.80".toBigDecimal()','jacocoViewModelUseCaseRepositoryVerification',
 ):
  assert control in text
 assert 'line_covered_ratio_minimum: 0.85' in policy
 assert 'branch_covered_ratio_minimum: 0.80' in policy
 assert 'gradle_script: "android/gradle/minduel-coverage.gradle.kts"' in policy

def test_every_android_library_module_has_consumer_shrinker_rules():
 missing=[]
 for build in (P/"android").glob("*/build.gradle.kts"):
  text=build.read_text(encoding="utf-8")
  if re.search(r'id\("minduel\.android\.(?:library(?:\.[a-z]+)?|feature)"\)',text):
   rules=build.with_name("consumer-rules.pro")
   if not rules.is_file():
    missing.append(str(rules.relative_to(P)))
 assert missing==[],f"Android library modules missing consumer shrinker rules: {missing}"
