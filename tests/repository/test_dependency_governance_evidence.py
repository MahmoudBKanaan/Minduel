from pathlib import Path

P=Path(__file__).resolve().parents[2]
EVIDENCE_TEMPLATE=P/"docs/release/evidence-templates/dependency-governance.txt"

def test_dependency_governance_evidence_template_names_all_required_checks():
 text=EVIDENCE_TEMPLATE.read_text(encoding="utf-8")
 commands=(
  "python tools/dependencies/validate_versions.py",
  "python -m pytest tools/dependencies/test_dynamic_version_fixtures.py",
  "python tools/dependencies/check_eol.py --as-of 2026-07-18",
 )
 for command in commands:
  assert command in text

def test_unexecuted_evidence_template_makes_no_success_claim():
 text=EVIDENCE_TEMPLATE.read_text(encoding="utf-8")
 assert "Status: NOT RUN" in text
 assert "Exit codes: NOT AVAILABLE" in text
 assert "Results: NOT AVAILABLE" in text
 assert "release remains NOT_READY" in text
 assert "No version-policy, dynamic-version, EOL or release-readiness claim is made." in text

def test_all_dependency_check_implementations_and_tests_exist():
 required=(
  "tools/dependencies/validate_versions.py",
  "tools/dependencies/test_validate_versions.py",
  "tools/dependencies/test_dynamic_version_fixtures.py",
  "tools/dependencies/check_eol.py",
  "tools/dependencies/test_check_eol.py",
 )
 assert all((P/path).is_file() for path in required)
