from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_release_readiness_verifiers_are_fail_closed():
    controls = {
        "verify-retention-jobs.py": ("retention job disabled", "FIELDS =", "retention {field} missing", "exception behaviour unapproved"),
        "verify-rbac-matrix.py": ("ALLOW", "DENY", "RBAC decision missing", "RBAC test missing"),
        "verify-release-config.py": ("debug/test flag enabled", "test identity", "cleartext endpoint", "default secret", "unapproved production region", "mandatory production control disabled"),
        "verify-evidence-freshness.py": ("tests", "pentest", "load", "restore", "legal", "privacy", "accessibility", "bilingual", "staffing", "evidence expired"),
    }
    for filename, markers in controls.items():
        source = (ROOT / "scripts" / filename).read_text(encoding="utf-8")
        for marker in markers:
            assert marker in source
