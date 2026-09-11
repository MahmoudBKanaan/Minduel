from pathlib import Path
import re
import subprocess
import yaml

ROOT=Path(__file__).resolve().parents[2]
REQUIRED_DIRECTORIES=(
 "android","backend","admin-web","contracts","infrastructure","docs","tests",
 "tools","scripts","config","build/evidence",
)
CANONICAL_SOURCE_DIRECTORIES=(
 "android","backend","admin-web","contracts","infrastructure","docs","tests",
 "tools","scripts","config",
)
REQUIRED_FILES=(
 ".editorconfig",".gitattributes",".gitignore",".tool-versions",".java-version",
 ".nvmrc","README.md","SECURITY.md","CONTRIBUTING.md","CODEOWNERS",
 "requirements.txt","scripts/bootstrap.py","scripts/bootstrap_python.py",
 "CONSTRUCTION_MANUAL_ACCEPTANCE.md","LICENSES/THIRD_PARTY_NOTICES.md",
 "docs/knowledge-base/Minduel_KB_V2.0.md",
 "docs/knowledge-base/SHA256SUMS.txt",
 "docs/adr/ADR-000-template.md",
 "docs/traceability/requirements.yaml",
 "docs/release/release-gates.yaml",
 "docs/release/git-policy.md",
 "scripts/bootstrap.sh","scripts/bootstrap.ps1",
 "scripts/build-all.sh","scripts/build-all.ps1",
 "scripts/test-all.sh","scripts/test-all.ps1",
 "scripts/lint-all.sh","scripts/lint-all.ps1",
 "scripts/scan-all.sh","scripts/scan-all.ps1",
 "scripts/start-local.sh","scripts/start-local.ps1",
 "scripts/stop-local.sh","scripts/stop-local.ps1",
 "scripts/reset-local.sh","scripts/reset-local.ps1",
 "scripts/verify-release.sh","scripts/verify-release.ps1",
 "scripts/verify-local-source.sh","scripts/verify-local-source.ps1",
)

def test_every_required_top_level_directory_exists():
 missing=[item for item in REQUIRED_DIRECTORIES if not (ROOT/item).is_dir()]
 assert missing==[],f"Missing required directories: {missing}"

def test_canonical_source_directories_are_normal_git_trees():
 invalid=[]
 for item in CANONICAL_SOURCE_DIRECTORIES:
  path=ROOT/item
  tracked_type=subprocess.run(
   ["git","cat-file","-t",f"HEAD:{item}"],
   cwd=ROOT,
   check=True,
   capture_output=True,
   text=True,
  ).stdout.strip()
  if not path.is_dir() or path.is_symlink() or tracked_type!="tree":
   invalid.append(item)
 assert invalid==[],f"Canonical source paths must be normal tracked directories: {invalid}"

def test_every_required_repository_file_exists():
 missing=[item for item in REQUIRED_FILES if not (ROOT/item).is_file()]
 assert missing==[],f"Missing required files: {missing}"

def test_git_repository_has_main_and_uses_an_integration_or_work_branch():
 assert (ROOT/".git").is_dir()
 local_main=subprocess.run(
  ["git", "show-ref", "--verify", "--quiet", "refs/heads/main"], cwd=ROOT
 ).returncode==0
 remote_main=subprocess.run(
  ["git", "show-ref", "--verify", "--quiet", "refs/remotes/origin/main"], cwd=ROOT
 ).returncode==0
 assert local_main or remote_main,"Neither local main nor origin/main exists"
 branch=subprocess.run(
  ["git", "branch", "--show-current"],
  cwd=ROOT,
  check=True,
  capture_output=True,
  text=True,
 ).stdout.strip()
 assert branch=="main" or re.fullmatch(r"(?:codex|feature|fix|docs|release)/[a-z0-9][a-z0-9._-]*",branch)

def test_repository_manifest_paths_and_entry_points_exist():
 manifest=yaml.safe_load((ROOT/"config/repository-manifest.yaml").read_text(encoding="utf-8"))
 repository=manifest["repository"]
 for key in ("normativeKnowledgeBase","structureDocument","localReadiness"):
  assert (ROOT/repository[key]).is_file(),f"Missing repository manifest path: {repository[key]}"
 components=manifest["components"]
 ids=[component["id"] for component in components]
 assert len(ids)==len(set(ids)),"Repository manifest component IDs must be unique"
 for component in components:
  path=ROOT/component["path"]
  entry_point=ROOT/component["entryPoint"]
  assert path.is_dir(),f"Missing component directory: {component['path']}"
  assert entry_point.exists(),f"Missing component entry point: {component['entryPoint']}"
  assert component["buildSystem"]
  assert isinstance(component["containerImages"],list)
  assert isinstance(component["exposedInterfaces"],list)
  assert component["owner"]

def test_no_nested_delivery_archives_or_machine_local_files_are_tracked():
 tracked=subprocess.run(
  ["git","ls-files","-z"],cwd=ROOT,check=True,capture_output=True
 ).stdout.decode("utf-8").split("\0")
 archive_suffixes=(".zip",".7z",".rar",".tar",".tar.gz",".tgz",".apk",".aab")
 archives=[path for path in tracked if path.lower().endswith(archive_suffixes)]
 local_files=[path for path in tracked if Path(path).name.lower()=="local.properties"]
 assert archives==[],f"Tracked delivery/application archives are prohibited: {archives}"
 assert local_files==[],f"Tracked machine-local Android files are prohibited: {local_files}"

def test_no_secret_bearing_filenames_are_tracked():
 tracked=subprocess.run(
  ["git","ls-files","-z"],cwd=ROOT,check=True,capture_output=True
 ).stdout.decode("utf-8").split("\0")
 prohibited_names={
  "github-recovery-codes.txt","id_rsa","id_ed25519","credentials.json",
  "service-account.json",
 }
 prohibited_suffixes=(".pem",".key",".crt",".cer",".der",".p12",".pfx",".jks",".keystore")
 findings=[]
 for path in tracked:
  name=Path(path).name.lower()
  raw_environment=name==".env" or (name.startswith(".env.") and not name.endswith((".example",".template")))
  if name in prohibited_names or name.endswith(prohibited_suffixes) or raw_environment:
   findings.append(path)
 assert findings==[],f"Tracked secret-bearing filenames are prohibited: {findings}"

def test_no_generated_dependency_cache_or_report_directories_are_tracked():
 tracked=subprocess.run(
  ["git","ls-files","-z"],cwd=ROOT,check=True,capture_output=True
 ).stdout.decode("utf-8").split("\0")
 prohibited_segments={
  "node_modules","target",".gradle",".idea","__pycache__",".pytest_cache",
  ".terraform","playwright-report","test-results",
 }
 findings=[]
 for path in tracked:
  parts=Path(path).parts
  lowered=tuple(part.lower() for part in parts)
  if any(part in prohibited_segments for part in lowered):
   findings.append(path)
  elif lowered and lowered[0]=="admin-web" and ("dist" in lowered or "coverage" in lowered):
   findings.append(path)
  elif lowered and lowered[0]=="android" and "build" in lowered:
   findings.append(path)
  elif lowered and lowered[0]=="build" and path!="build/evidence/.gitkeep":
   findings.append(path)
 assert findings==[],f"Tracked generated/cache/report paths are prohibited: {findings}"
