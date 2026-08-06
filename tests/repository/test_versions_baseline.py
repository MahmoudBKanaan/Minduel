from pathlib import Path
import json
import re
import yaml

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
  "livekit_server":"1.13.5","livekit_android":"2.27.0",
  "node":"24.18.0","react":"19.2.7",
 }
 assert {key:scalar(text,key) for key in expected}==expected
 assert re.search(r"(?m)^    compile_sdk: 37$",text)
 assert re.search(r"(?m)^    target_sdk: 36$",text)
 assert re.search(r"(?m)^    min_sdk: 28$",text)

def test_baseline_is_locked_and_forbids_dynamic_versions():
 text=VERSIONS.read_text(encoding="utf-8")
 assert 'status: "locked"' in text
 assert "dynamic_versions_allowed: false" in text
 assert "upgrades_require_compatibility_tests: true" in text

def test_exact_supported_local_toolchain_is_machine_readable_and_documented():
 root=VERSIONS.parents[1]
 manifest=yaml.safe_load((root/"config/local-toolchain.yaml").read_text(encoding="utf-8"))
 tools=manifest["tools"]
 expected={
  "jdk":"25.0.3+9-LTS",
  "mavenWrapper":"3.3.4",
  "androidStudio":"2026.1.2",
  "kotlin":"2.4.10",
  "androidGradlePlugin":"9.3.0",
  "gradleWrapper":"9.5.1",
  "node":"24.18.0",
  "pnpm":"11.4.0",
  "python":"3.13.14",
  "terraform":"1.15.5",
  "dockerEngine":"29.6.2",
  "dockerCompose":"5.1.4",
 }
 assert {name:tools[name]["version"] for name in expected}==expected
 assert tools["mavenWrapper"]["distributionVersion"]=="3.9.16"
 assert tools["androidSdk"]=={
  "platform":"android-37.0","compileSdk":37,"targetSdk":36,"minSdk":28,
  "buildTools":"36.0.0","platformTools":"36.0.0","adb":"36.0.0-13206524",
  "emulator":"37.1.11",
  "twoDeviceSystemImage":"system-images;android-36;google_apis_playstore;x86_64",
 }
 assert tools["localTls"]["preferred"]=={"tool":"openssl","version":"3.5.7"}
 assert tools["localTls"]["permittedAlternative"]=={"tool":"mkcert","version":"1.4.4"}
 document=(root/"docs/engineering/local-toolchain.md").read_text(encoding="utf-8")
 for value in (*expected.values(),"3.9.16","36.0.0-13206524","3.5.7","1.4.4"):
  assert f"`{value}`" in document
 tool_versions=(root/".tool-versions").read_text(encoding="utf-8")
 assert "java temurin-25.0.3+9" in tool_versions
 assert "python 3.13.14" in tool_versions

def test_node_and_pnpm_are_pinned_consistently_for_local_and_package_tools():
 root=VERSIONS.parents[1]
 package=json.loads((root/"admin-web/package.json").read_text(encoding="utf-8"))
 assert package["packageManager"]=="pnpm@11.4.0"
 assert package["engines"]=={"node":"24.18.0","pnpm":"11.4.0"}
 assert (root/".nvmrc").read_text(encoding="utf-8").strip()=="24.18.0"
 tool_versions=(root/".tool-versions").read_text(encoding="utf-8").splitlines()
 assert "nodejs 24.18.0" in tool_versions
 assert "pnpm 11.4.0" in tool_versions

def test_python_tool_dependencies_are_fully_pinned_and_bootstrapped_in_isolation():
 root=VERSIONS.parents[1]
 requirements=(root/"requirements.txt").read_text(encoding="utf-8").splitlines()
 packages=[line for line in requirements if line and not line.startswith("#")]
 assert packages
 assert all(re.fullmatch(r"[A-Za-z0-9_.-]+==[A-Za-z0-9_.+-]+",line) for line in packages)
 bootstrap=(root/"scripts/bootstrap_python.py").read_text(encoding="utf-8")
 assert "SUPPORTED_PYTHON = (3, 13, 14)" in bootstrap
 assert 'sys.executable, "-m", "venv"' in bootstrap
 assert '"--requirement"' in bootstrap
 workflow=(root/".github/workflows/ci.yml").read_text(encoding="utf-8")
 assert 'PYTHON_VERSION: "3.13.14"' in workflow
 assert workflow.count("--requirement requirements.txt")>=2
