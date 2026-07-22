from pathlib import Path
import re
A=Path(__file__).resolve().parents[2]/"android"
E={"core-security":"minduel.android.library","core-testing":"minduel.android.library","feature-startup":"minduel.android.feature","feature-language":"minduel.android.feature","feature-onboarding":"minduel.android.feature"}
def test_only_assigned_plugins():
 for n,p in E.items():
  b=(A/n/"build.gradle.kts").read_text();assert re.findall(r'id\\("([^"]+)"\\)',b.split("dependencies",1)[0])==[p]
def test_source_sets():
 for n in E:
  for s in ("src/main","src/test","src/androidTest"):assert (A/n/s).is_dir()
def test_feature_convention_registered():assert 'id = "minduel.android.feature"' in (A/"build-logic/build.gradle.kts").read_text()

