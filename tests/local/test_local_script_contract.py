from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_local_scripts_have_required_safety_and_workflow_steps() -> None:
    implementation = (ROOT / "scripts" / "local_stack.py").read_text(encoding="utf-8")
    assert 'ENVIRONMENT = ROOT / ".env.local"' in implementation
    assert 'PROJECT = "minduel-local"' in implementation
    assert 'expected = "RESET MINDUEL LOCAL"' in implementation
    assert '"down", "--volumes", "--remove-orphans"' in implementation
    assert "apply_sql" in implementation
    assert "001_synthetic_local_seed.sql" in implementation
    assert "health_checks()" in implementation


def test_local_tls_material_is_short_lived_ignored_and_documented() -> None:
    generator = (ROOT / "scripts" / "create-local-tls.py").read_text(encoding="utf-8")
    documentation = (ROOT / "docs" / "engineering" / "local-tls.md").read_text(encoding="utf-8")
    gitignore = (ROOT / ".gitignore").read_text(encoding="utf-8")
    assert '"-days",\n            "30"' in generator
    assert 'ROOT / "build" / "local-tls"' in generator
    assert "MUST NOT" in documentation
    assert "**/build/" in gitignore or "build/" in gitignore
