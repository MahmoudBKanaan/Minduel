from pathlib import Path
import re
A=Path(__file__).resolve().parents[2]/"android";E={"feature-auth":":feature:auth","feature-consent":":feature-consent","feature-profile":":feature:profile","feature-assessment":":feature:assessment","feature-discovery":":feature:discovery"}
def test_only_feature_convention():
 for n in E:
  b=(A/n/"build.gradle.kts").read_text();assert re.findall(r'id\\("([^"]+)"\\)',b.split("dependencies",1)[0])==["minduel.android.feature"]
def test_source_sets():
 for n in E:
  for s in ("src/main","src/test","src/androidTest"):assert (A/n/s).is_dir()
def test_settings():
 s=(A/"settings.gradle.kts").read_text()
 for n,l in E.items():
  assert f'"{l}"' in s
  if l.count(":")>1:assert f'project("{l}").projectDir = file("{n}")' in s

