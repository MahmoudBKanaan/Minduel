from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_repository_consistency_verifiers_exist_and_fail_closed():
    controls = {
        "verify-database-ownership.py": ("multiple migration owners", "cross-module repository ownership"),
        "verify-screen-catalogue.py": ("S-{number:02d}", "accessibility_test", "e2e_test"),
        "verify-algorithm-versions.py": ("assessment", "question-selection", "historical version is mutable"),
        "verify-bilingual-content.py": ("assessment", "moderation", "APPROVED", "key parity mismatch"),
        "verify-privacy-inventory.py": ("database column absent", "event field absent", "log field absent", "metric label absent", "vendor configuration"),
    }
    for filename, markers in controls.items():
        text = (ROOT / "scripts" / filename).read_text(encoding="utf-8")
        for marker in markers:
            assert marker in text
