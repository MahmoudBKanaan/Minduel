import hashlib
import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SEED = ROOT / "infrastructure" / "postgres" / "seed" / "001_synthetic_local_seed.sql"


def test_local_seed_is_post_migration_idempotent_and_not_a_flyway_migration() -> None:
    sql = SEED.read_text(encoding="utf-8")

    assert "Deterministic synthetic/local content only" in sql
    assert "ON CONFLICT" in sql
    assert "minduel.local_seed_manifest" in sql
    assert "BEGIN;" in sql and "COMMIT;" in sql
    assert "db/migration" not in SEED.as_posix()


def test_local_seed_contains_required_policy_avatar_alias_and_bilingual_content() -> None:
    sql = SEED.read_text(encoding="utf-8")

    for policy_type in (
        "TERMS", "PRIVACY", "COMMUNITY_RULES", "PROFILING",
        "MATCHING_USE", "OPTIONAL_ANALYTICS", "MARKETING",
    ):
        assert f"('{policy_type}', 'local-1.0.0')" in sql
    assert "minduel.policy_localisation" in sql
    assert "minduel.avatar" in sql
    assert "minduel.local_alias_validation_reference" in sql
    assert "profile_avatar_a01" in sql and "profile_avatar_a06" in sql
    assert "generate_series(1, 100)" in sql
    assert "generate_series(1, 32)" in sql
    assert "local-acp1-en-1.0.0" in sql
    assert "local-acp1-ar-1.0.0" in sql
    assert "reverse_key" in sql and "item_quality" in sql
    assert "assessment_item_localisation" in sql and "item_weight" in sql


def test_curated_avatar_hashes_match_the_bundled_android_assets() -> None:
    sql = SEED.read_text(encoding="utf-8")
    declared = dict(re.findall(r"\('(profile_avatar_a\d{2})', '([0-9a-f]{64})', \d+\)", sql))

    assert len(declared) == 6
    asset_root = ROOT / "android/feature-profile/src/main/res/drawable-nodpi"
    for key, expected_hash in declared.items():
        actual_hash = hashlib.sha256((asset_root / f"{key}.webp").read_bytes()).hexdigest()
        assert actual_hash == expected_hash
