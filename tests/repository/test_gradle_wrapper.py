from pathlib import Path

WRAPPER=Path(__file__).resolve().parents[2]/"android/gradle/wrapper/gradle-wrapper.properties"

def properties():
 result={}
 for line in WRAPPER.read_text(encoding="utf-8").splitlines():
  if line and not line.startswith("#"):
   key,value=line.split("=",1);result[key]=value
 return result

def test_gradle_wrapper_uses_exact_pinned_binary_distribution():
 values=properties()
 assert values["distributionUrl"]=="https\\://services.gradle.org/distributions/gradle-9.5.1-bin.zip"
 assert values["distributionSha256Sum"]=="bafc141b619ad6350fd975fc903156dd5c151998cc8b058e8c1044ab5f7b031f"

def test_gradle_wrapper_validates_url_and_has_bounded_timeout():
 values=properties()
 assert values["validateDistributionUrl"]=="true"
 assert values["networkTimeout"]=="10000"
 assert values["distributionBase"]=="GRADLE_USER_HOME"
 assert values["zipStoreBase"]=="GRADLE_USER_HOME"

