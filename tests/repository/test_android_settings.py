from pathlib import Path
import re
import xml.etree.ElementTree as ET

ANDROID=Path(__file__).resolve().parents[2]/"android"
EXPECTED={
 ":app",":core:model",":core:network",":core:realtime",":core:media",
 ":core:database",":core:datastore",":core:security",":core:designsystem",
 ":feature:auth",":feature:assessment",":feature:discovery",":feature:matching",
 ":feature:battle",":feature:profile",":core-common",
}

def test_settings_name_repositories_and_modules():
 text=(ANDROID/"settings.gradle.kts").read_text(encoding="utf-8")
 assert 'rootProject.name = "minduel-android"' in text
 assert text.count("google()")==2
 assert text.count("mavenCentral()")==2
 assert "RepositoriesMode.FAIL_ON_PROJECT_REPOS" in text
 assert EXPECTED <= set(re.findall(r'"(:[^"]+)"',text))

def test_every_included_module_directory_exists():
 for module in EXPECTED:
  assert (ANDROID/module.lstrip(":").replace(":", "/")).is_dir()

def test_strict_dependency_verification_is_required():
 settings=(ANDROID/"settings.gradle.kts").read_text()
 props=(ANDROID/"gradle.properties").read_text()
 assert 'check(verificationMetadata.isFile)' in settings
 assert "org.gradle.dependency.verification=strict" in props
 root=ET.parse(ANDROID/"gradle/verification-metadata.xml").getroot()
 ns={"v":"https://schema.gradle.org/dependency-verification"}
 assert root.findtext("v:configuration/v:verify-metadata",namespaces=ns)=="true"
 assert root.findtext("v:configuration/v:verify-signatures",namespaces=ns) in {"true", "false"}
 assert root.findall("v:components/v:component", namespaces=ns)

def test_dependency_metadata_generation_is_confined_to_review_documentation():
 procedure=(ANDROID.parent/"docs/engineering/android-dependency-verification.md").read_text(encoding="utf-8")
 assert "--write-verification-metadata sha256" in procedure
 assert "dedicated dependency-upgrade branch" in procedure
 assert "security review" in procedure
 for controlled_root in (ANDROID.parent/"scripts",ANDROID.parent/".github"):
  for path in controlled_root.rglob("*"):
   if path.is_file():
    assert "--write-verification-metadata" not in path.read_text(encoding="utf-8",errors="ignore")
