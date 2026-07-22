from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
WORKFLOW = ROOT / ".github/workflows/ci.yml"


def workflow_text() -> str:
    return WORKFLOW.read_text(encoding="utf-8")


def test_ci_triggers_and_permissions_are_fail_closed():
    text = workflow_text()
    assert "pull_request:" in text
    assert "branches: [main, develop]" in text
    assert "permissions:\n  contents: read" in text
    assert "persist-credentials: false" in text
    assert "CI / required" not in text  # rendered check name is workflow/job: CI / Required


def test_ci_covers_every_required_local_gate():
    text = workflow_text()
    jobs = ("source", "python-tests", "backend", "admin-web", "android", "terraform", "security", "containers", "required")
    for job in jobs:
        assert f"  {job}:\n" in text
    assert "needs: [source, python-tests, backend, admin-web, android, terraform, security, containers]" in text


def test_actions_are_immutable_and_security_controls_are_present():
    text = workflow_text()
    for line in text.splitlines():
        if "uses:" in line:
            reference = line.split("uses:", 1)[1].split("#", 1)[0].strip()
            assert "@" in reference
            assert len(reference.rsplit("@", 1)[1]) == 40
    for control in ("semgrep", "trivy", "gitleaks", "checkov", "mobsfscan", "cyclonedx", "--read-only"):
        assert control in text.lower()


def test_ci_keeps_deployment_and_release_approval_separate():
    text = workflow_text()
    assert "terraform apply" not in text
    assert "--require-ready" not in text
    assert "id-token: write" not in text
