from pathlib import Path

import yaml


ROOT = Path(__file__).resolve().parents[2]
EXPECTED_GATES = {
    "specification",
    "implementation",
    "assessment",
    "safety",
    "legal-privacy",
    "security",
    "reliability",
    "performance",
    "ddos-abuse",
    "accessibility-localisation",
    "operations",
    "store-release",
}
APPROVAL_ROLES = {"Product", "Engineering", "Security", "PrivacyLegal", "TrustSafety", "Operations"}


def test_gate_catalogue_covers_every_kb_section_40_gate():
    catalogue = yaml.safe_load((ROOT / "release/gates/gates.yaml").read_text(encoding="utf-8"))
    gates = catalogue["gates"]
    assert catalogue["knowledge_base_section"] == "40. Commercial production release gates"
    assert {gate["id"] for gate in gates} == EXPECTED_GATES
    for gate in gates:
        assert gate["owner"] in APPROVAL_ROLES
        assert gate["evidence_paths"]
        assert all(path.startswith("gates/") for path in gate["evidence_paths"])
        assert isinstance(gate["validity_days"], int) and gate["validity_days"] > 0
        assert set(gate["approval_roles"]) <= APPROVAL_ROLES
        assert gate["approval_roles"]


def test_production_workflow_requires_signed_exact_digest_gate_result():
    workflow = (ROOT / ".github/workflows/16-production-canary.yml").read_text(encoding="utf-8")
    for control in (
        "section-40-gate-evaluation.json",
        "section-40-gate-evaluation.sigstore.json",
        "cosign verify-blob",
        '.status == "PASS"',
        '.environment == "production"',
        ".artifactDigests.backend == $digest",
    ):
        assert control in workflow
