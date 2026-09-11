from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_local_resource_budget_has_required_functional_guards() -> None:
    script = (ROOT / "tools" / "check_local_resource_budget.ps1").read_text(encoding="utf-8")
    assert "800" in script
    assert "1536" in script
    assert "backend CPU" in script
    assert "scheduled-job errors" in script
    assert "docker stats --no-stream" in script
