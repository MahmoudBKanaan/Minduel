from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_local_ci_covers_kb_pipeline_gates():
    runner = (ROOT / "scripts/local_ci.py").read_text(encoding="utf-8")
    for stage in ("dependencies", "source", "static", "unit", "integration", "infrastructure", "security", "package"):
        assert f'"{stage}"' in runner
    for control in ("semgrep", "trivy", "gitleaks", "checkov", "mobsfscan", "pytest", "syft"):
        assert control in runner
    assert "cyclonedx-json={evidence}" in runner
    assert '"--read-only"' in runner
    assert "missingEnvironment" in runner
    assert "summary.json" in runner
    assert "continue-on-error" in runner


def test_local_ci_has_cross_platform_entry_points_and_make_targets():
    assert (ROOT / "scripts/local-ci.ps1").is_file()
    assert (ROOT / "scripts/local-ci.sh").is_file()
    makefile = (ROOT / "Makefile").read_text(encoding="utf-8")
    assert "ci:\n\tsh ./scripts/local-ci.sh --profile full" in makefile
    assert "ci-quick:\n\tsh ./scripts/local-ci.sh --profile quick" in makefile


def test_local_ci_fails_preflight_when_required_tools_are_missing():
    runner = (ROOT / "scripts/local_ci.py").read_text(encoding="utf-8")
    assert "missing required tools" in runner
    assert "return 2" in runner
    assert '"status": "FAIL"' in runner
