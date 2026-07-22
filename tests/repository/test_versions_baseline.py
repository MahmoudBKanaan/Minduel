from pathlib import Path
import re

VERSIONS=Path(__file__).resolve().parents[2]/"config/versions.yaml"

def scalar(text,key):
 match=re.search(rf'^  {re.escape(key)}: "([^"]+)"$',text,re.MULTILINE)
 assert match is not None,f"missing version: {key}"
 return match.group(1)

def test_commercial_versions_are_exactly_pinned():
 text=VERSIONS.read_text(encoding="utf-8")
 expected={
  "kotlin":"2.4.10","android_gradle_plugin":"9.3.0","gradle":"9.5.1",
  "java":"25","spring_boot":"4.1.0","postgresql":"18.4","redis":"8.8",
  "livekit_server":"1.12.0","livekit_android":"2.27.0",
  "node":"24.18.0","react":"19.2.7",
 }
 assert {key:scalar(text,key) for key in expected}==expected
 assert re.search(r"(?m)^    compile_sdk: 36$",text)
 assert re.search(r"(?m)^    target_sdk: 36$",text)
 assert re.search(r"(?m)^    min_sdk: 28$",text)

def test_baseline_is_locked_and_forbids_dynamic_versions():
 text=VERSIONS.read_text(encoding="utf-8")
 assert 'status: "locked"' in text
 assert "dynamic_versions_allowed: false" in text
 assert "upgrades_require_compatibility_tests: true" in text

