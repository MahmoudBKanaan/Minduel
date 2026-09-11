from pathlib import Path
import hashlib
import subprocess

ROOT=Path(__file__).resolve().parents[2]
WRAPPER=ROOT/"android/gradle/wrapper/gradle-wrapper.properties"
WRAPPER_JAR=WRAPPER.with_name("gradle-wrapper.jar")
CHECKSUMS=WRAPPER.with_name("SHA256SUMS.txt")
WRAPPER_SHA256="497c8c2a7e5031f6aa847f88104aa80a93532ec32ee17bdb8d1d2f67a194a9c7"
MAVEN_WRAPPER=ROOT/"backend/.mvn/wrapper/maven-wrapper.properties"
MAVEN_WRAPPER_JAR=MAVEN_WRAPPER.with_name("maven-wrapper.jar")
MAVEN_WRAPPER_SHA256="4e2fbf6554bc8a4702cdfdd3bef464f423393d784ddbb037216320ce55d5e4e1"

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

def test_gradle_wrapper_jar_matches_official_committed_checksum():
 assert WRAPPER_JAR.is_file()
 actual=hashlib.sha256(WRAPPER_JAR.read_bytes()).hexdigest()
 committed=CHECKSUMS.read_text(encoding="utf-8").split()[0]
 assert actual==WRAPPER_SHA256
 assert committed==WRAPPER_SHA256

def test_maven_wrapper_is_complete_and_exactly_pinned():
 values={}
 for line in MAVEN_WRAPPER.read_text(encoding="utf-8").splitlines():
  if line and not line.startswith("#"):
   key,value=line.split("=",1);values[key]=value
 assert values["wrapperVersion"]=="3.3.4"
 assert "/apache-maven/3.9.16/" in values["distributionUrl"]
 assert values["distributionSha256Sum"]=="5af3b743dd8b876b5c45da33b676251e5f1687712644abb4ee519ca56e1d89ce"
 assert values["wrapperSha256Sum"]==MAVEN_WRAPPER_SHA256
 assert hashlib.sha256(MAVEN_WRAPPER_JAR.read_bytes()).hexdigest()==MAVEN_WRAPPER_SHA256
 assert (ROOT/"backend/mvnw").is_file()
 assert (ROOT/"backend/mvnw.cmd").is_file()

def test_posix_wrapper_launchers_are_tracked_executable():
 for path in ("backend/mvnw","android/gradlew"):
  entry=subprocess.run(
   ["git","ls-files","--stage","--",path],cwd=ROOT,check=True,capture_output=True,text=True,
  ).stdout
  assert entry.startswith("100755 "),f"{path} must be executable in a POSIX fresh clone"
