import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_completion_record_schema_has_all_governed_fields():
    schema = json.loads((ROOT / "docs/construction/completion.schema.json").read_text(encoding="utf-8"))
    assert set(schema["required"]) == {
        "taskNumber", "commit", "pullRequest", "executor", "startedAt", "endedAt",
        "result", "filesChanged", "testsRun", "evidence", "reviewer",
    }
    assert schema["additionalProperties"] is False


def test_windows_clean_build_has_bash_equivalent_security_controls():
    powershell = (ROOT / "scripts/verify-empty-folder-build.ps1").read_text(encoding="utf-8")
    for control in (
        "git clone --no-checkout --filter=blob:none", "git tag -v", "git rev-parse",
        "git fsck --full", "git archive", "Get-FileHash -Algorithm SHA256",
        "validate_versions.py", "install --frozen-lockfile", "bootstrap.ps1",
        "build-all.ps1", "lint-all.ps1", "python -m pytest",
        "mvnw.cmd --batch-mode test", "gradlew.bat --no-daemon test",
    ):
        assert control in powershell
    assert "exit 2" in powershell and "exit 1" in powershell


def test_contract_verifier_covers_all_required_surfaces():
    script = (ROOT / "scripts/verify-contract-implementation.py").read_text(encoding="utf-8")
    for control in (
        "operationId", "backend handler missing", "generated client missing",
        "generated client drift", "REST contract test missing",
        "WebSocket command handler missing", "WebSocket command mapper missing",
        "WebSocket example missing", "WebSocket contract tests",
    ):
        assert control in script
