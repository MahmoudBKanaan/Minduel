from pathlib import Path

P=Path(__file__).resolve().parents[2]/"minduel"
POLICY=P/"docs/engineering/dependency-upgrade-policy.md"

def test_security_patch_requires_all_four_verification_controls():
 text=POLICY.read_text(encoding="utf-8")
 for control in ("Compatibility verification","Regression verification","SBOM verification","Staging verification"):
  assert f"**{control}:**" in text
 assert "MUST NOT be merged into a release candidate or deployed until all four controls" in text

def test_policy_prohibits_automatic_or_dynamic_patch_approval():
 text=POLICY.read_text(encoding="utf-8")
 assert "dynamic versions are prohibited" in text
 assert "green dependency bot" in text
 assert "does not authorise later patches" in text
 assert "Any failed compatibility, regression, SBOM or staging check rejects the update." in text

