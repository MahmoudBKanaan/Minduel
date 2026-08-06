from pathlib import Path
import re
import subprocess

ROOT=Path(__file__).resolve().parents[2]
REQUIRED_DIRECTORIES=(
 "android","backend","admin-web","contracts","infrastructure","docs","tests",
 "tools","scripts","config","build/evidence",
)
REQUIRED_FILES=(
 ".editorconfig",".gitattributes",".gitignore",".tool-versions",".java-version",
 ".nvmrc","README.md","SECURITY.md","CONTRIBUTING.md","CODEOWNERS",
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
)

def test_every_required_top_level_directory_exists():
 missing=[item for item in REQUIRED_DIRECTORIES if not (ROOT/item).is_dir()]
 assert missing==[],f"Missing required directories: {missing}"

def test_every_required_repository_file_exists():
 missing=[item for item in REQUIRED_FILES if not (ROOT/item).is_file()]
 assert missing==[],f"Missing required files: {missing}"

def test_git_repository_has_main_and_uses_an_integration_or_work_branch():
 assert (ROOT/".git").is_dir()
 subprocess.run(
  ["git", "show-ref", "--verify", "--quiet", "refs/heads/main"],
  cwd=ROOT,
  check=True,
 )
 branch=subprocess.run(
  ["git", "branch", "--show-current"],
  cwd=ROOT,
  check=True,
  capture_output=True,
  text=True,
 ).stdout.strip()
 assert branch=="main" or re.fullmatch(r"(?:codex|feature|fix|docs|release)/[a-z0-9][a-z0-9._-]*",branch)
