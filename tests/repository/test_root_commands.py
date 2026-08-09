from pathlib import Path
import re
P=Path(__file__).resolve().parents[2]

def test_repository_structure_documents_all_root_directories_and_boundary():
 t=(P/"docs/architecture/repository-structure.md").read_text()
 for item in ("android/","backend/","admin-web/","contracts/","infrastructure/","docs/","tests/","tools/","scripts/","config/","build/evidence/"):
  assert f"`{item}`" in t
 assert "Application code MUST live only in its assigned project directory" in t

def test_naming_conventions_cover_required_styles():
 t=(P/"docs/engineering/naming-conventions.md").read_text()
 for phrase in ("lowercase kebab-case","UpperCamelCase","lowerCamelCase","snake_case","stable `UPPER_SNAKE_CASE`"):
  assert phrase in t

def test_encoding_and_localisation_controls():
 t=(P/"docs/engineering/encoding-localisation.md").read_text()
 for phrase in ("UTF-8","Hard-coded user-facing strings","assumes English word order","Arabic RTL testing"):
  assert phrase in t

def test_makefile_targets_are_thin_script_wrappers():
 t=(P/"Makefile").read_text()
 expected={"bootstrap":"bootstrap.sh","build":"build-all.sh","test":"test-all.sh","lint":"lint-all.sh","scan":"scan-all.sh","verify-local-source":"verify-local-source.sh","release-verify":"verify-release.sh"}
 for target,script in expected.items():
  assert re.search(rf"(?m)^{re.escape(target)}:\n(?:\t.*\n)*\t.*scripts/{re.escape(script)}",t)

def test_all_wrapper_pairs_delegate_to_identical_shared_plan_help():
 plans=("build-all","test-all","lint-all","scan-all","verify-release")
 runner=(P/"scripts/run.py").read_text()
 for plan in plans:
  sh=(P/f"scripts/{plan}.sh").read_text(); ps=(P/f"scripts/{plan}.ps1").read_text()
  assert f"run.py\" {plan}" in sh and f"'run.py') {plan}" in ps
  assert f'"{plan}"' in runner
 assert '"--help"' in runner and "PLAN_HELP" in runner

def test_local_lifecycle_wrappers_delegate_to_one_authoritative_entry_point():
 runner=(P/"scripts/run.py").read_text()
 implementation=(P/"scripts/local_stack.py").read_text()
 makefile=(P/"Makefile").read_text()
 for plan,command in (("start-local","start"),("stop-local","stop"),("reset-local","reset")):
  sh=(P/f"scripts/{plan}.sh").read_text(); ps=(P/f"scripts/{plan}.ps1").read_text()
  assert f'"$SCRIPT_DIR/local_stack.py" {command}' in sh
  assert f"'local_stack.py') {command}" in ps
  assert f'"{command}"' in implementation
 assert "infrastructure/local/docker-compose.yml" not in runner
 assert 'ROOT / "infrastructure" / "compose" / "compose.yaml"' in implementation
 assert all(f'"{plan}":' not in runner for plan in ("start-local","stop-local","reset-local"))
 assert re.search(r"(?m)^local-up:\n\t.*scripts/local_stack.py start",makefile)
 assert re.search(r"(?m)^local-stop:\n\t.*scripts/local_stack.py stop",makefile)
 assert re.search(r"(?m)^local-reset:\n\t.*scripts/local_stack.py reset",makefile)

def test_backend_plans_use_the_maven_wrapper_and_not_gradle():
 runner=(P/"scripts/run.py").read_text()
 assert 'MAVEN_WRAPPER="./mvnw.cmd" if os.name=="nt" else "./mvnw"' in runner
 assert '(ROOT/"backend",[GRADLE_WRAPPER' not in runner

def test_bootstrap_wrappers_delegate_to_the_actionable_toolchain_preflight():
 sh=(P/"scripts/bootstrap.sh").read_text(); ps=(P/"scripts/bootstrap.ps1").read_text()
 implementation=(P/"scripts/bootstrap.py").read_text()
 assert '"$SCRIPT_DIR/bootstrap.py"' in sh
 assert "'bootstrap.py')" in ps
 for phrase in ("Docker Engine","Android SDK root","Maven distribution","Fix:"):
  assert phrase in implementation
 assert '"bootstrap":' not in (P/"scripts/run.py").read_text()

def test_verify_local_source_plan_contains_every_phase_two_gate():
 plan=(P/"scripts/verify_local_source.py").read_text()
 for phrase in (
  '"clean", "verify"','"clean", "test", "lint", "assembleLocalReviewDebug"',
  '"install", "--frozen-lockfile"','"admin typecheck"','"admin lint"',
  '"admin unit tests"','"admin production bundle"','"tests", "tools", "scripts"',
  'verify-contract-implementation.py','docker, "compose"','"fmt", "-check", "-recursive"',
 ):
  assert phrase in plan
