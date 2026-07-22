from pathlib import Path


ROOT = Path(__file__).parents[2]


def test_quality_gate_requires_digest_pinned_offline_tooling_and_all_generators():
    script = (ROOT / "tools/contracts/openapi-quality-gate.ps1").read_text(encoding="utf-8")
    assert "@sha256:" in script
    assert "--network none" in script
    assert '"spring", "kotlin", "typescript-fetch"' in script
    assert "check_generated_client_drift.mjs" in script


def test_backward_compatibility_baseline_exists():
    assert (ROOT / "contracts/openapi/baseline/minduel-v1.yaml").exists()
