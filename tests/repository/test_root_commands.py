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
 expected={"bootstrap":"bootstrap.sh","build":"build-all.sh","test":"test-all.sh","lint":"lint-all.sh","scan":"scan-all.sh","local-up":"start-local.sh","local-down":"stop-local.sh","local-reset":"reset-local.sh","release-verify":"verify-release.sh"}
 for target,script in expected.items():
  assert re.search(rf"(?m)^{re.escape(target)}:\n(?:\t.*\n)*\t.*scripts/{re.escape(script)}",t)

def test_all_wrapper_pairs_delegate_to_identical_shared_plan_help():
 plans=("bootstrap","build-all","test-all","lint-all","scan-all","stop-local","verify-release")
 runner=(P/"scripts/run.py").read_text()
 for plan in plans:
  sh=(P/f"scripts/{plan}.sh").read_text(); ps=(P/f"scripts/{plan}.ps1").read_text()
  assert f"run.py\" {plan}" in sh and f"'run.py') {plan}" in ps
  assert f'"{plan}"' in runner
 assert '"--help"' in runner and "PLAN_HELP" in runner

def test_stateful_local_wrappers_delegate_to_guarded_entry_points():
 for plan in ("start-local", "reset-local"):
  sh=(P/f"scripts/{plan}.sh").read_text(); ps=(P/f"scripts/{plan}.ps1").read_text()
  assert f'"$SCRIPT_DIR/{plan}"' in sh
  assert f"'{plan}')" in ps
