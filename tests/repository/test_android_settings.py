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


def configured_modules():
 text=(ANDROID/"settings.gradle.kts").read_text(encoding="utf-8")
 include_block=re.search(r"\binclude\((.*?)^\)",text,re.DOTALL|re.MULTILINE)
 assert include_block is not None,"settings.gradle.kts must declare its modules in include(...)"
 included=set(re.findall(r'"(:[^"]+)"',include_block.group(1)))
 mappings=dict(re.findall(
  r'project\("(:[^"]+)"\)\.projectDir\s*=\s*file\("([^"]+)"\)',
  text,
  re.DOTALL,
 ))
 return text,included,mappings

def test_settings_name_repositories_and_modules():
 text,included,_=configured_modules()
 assert 'rootProject.name = "minduel-android"' in text
 assert text.count("google()")==2
 assert text.count("mavenCentral()")==2
 assert "RepositoriesMode.FAIL_ON_PROJECT_REPOS" in text
 assert EXPECTED <= included

def test_every_included_module_resolves_to_a_buildable_directory():
 _,included,mappings=configured_modules()
 assert set(mappings)<=included,"projectDir mappings must refer to included modules"
 resolved={}
 for module in sorted(included):
  relative=mappings.get(module,module.lstrip(":").replace(":","/"))
  directory=(ANDROID/relative).resolve()
  assert directory.is_dir(),f"{module} resolves to missing directory: {directory}"
  assert (directory/"build.gradle.kts").is_file(),f"{module} has no build.gradle.kts: {directory}"
  assert directory not in resolved,f"{module} and {resolved.get(directory)} resolve to {directory}"
  resolved[directory]=module

def test_included_build_logic_directory_has_a_kotlin_build_file():
 text,_,_=configured_modules()
 for relative in re.findall(r'includeBuild\("([^"]+)"\)',text):
  directory=(ANDROID/relative).resolve()
  assert directory.is_dir(),f"included build is missing: {directory}"
  assert (directory/"build.gradle.kts").is_file(),f"included build has no build.gradle.kts: {directory}"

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
