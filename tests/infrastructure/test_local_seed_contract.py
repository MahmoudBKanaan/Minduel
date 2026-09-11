import hashlib
import json
import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SEED = ROOT / "infrastructure" / "postgres" / "seed" / "001_synthetic_local_seed.sql"
SEED_DIRECTORY = SEED.parent
COMPLETE_DEMO_SEED = SEED_DIRECTORY / "006_complete_demonstration_dataset.sql"
CONSENT_POLICY_SEED = SEED_DIRECTORY / "007_complete_consent_policies.sql"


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


def test_playable_catalogue_identity_and_history_seed_contract() -> None:
    catalogue = (SEED_DIRECTORY / "002_playable_catalogue.sql").read_text(encoding="utf-8")
    identities = (SEED_DIRECTORY / "003_local_identities.sql").read_text(encoding="utf-8")
    history = (SEED_DIRECTORY / "004_acceptance_history.sql").read_text(encoding="utf-8")

    assert "generate_series(1, 12)" in catalogue
    assert "local-conversation-en" in catalogue and "local-conversation-ar" in catalogue
    assert "GENERAL_AUDIENCE" in catalogue and "scoring_guidance" in catalogue
    assert "question_affinity_target" in catalogue and "competition_vector" in catalogue
    assert "ANDROID_ONBOARDING" in identities and "ordinary-registration" in identities
    assert "assessment_progress" in identities and "status = 'COMPLETED'" in identities
    for role in (
        "CONTENT_EDITOR", "CONTENT_REVIEWER", "MODERATOR", "TRUST_SAFETY_LEAD",
        "PRIVACY_OPERATOR", "SUPPORT_AGENT", "SYSTEM_ADMINISTRATOR", "SECURITY_AUDITOR",
    ):
        assert role in SEED.read_text(encoding="utf-8")
    assert "generate_series(1, 10)" in history
    assert "minduel.battle_result" in history and "minduel.deletion_tombstone" in history


def test_seed_manifest_hashes_the_canonical_fixture_contract() -> None:
    manifest = json.loads((SEED_DIRECTORY / "manifest.json").read_text(encoding="utf-8"))
    actual = hashlib.sha256(manifest["canonicalPayload"].encode("utf-8")).hexdigest()

    assert manifest["seedVersion"] == "minduel-local-v2"
    assert actual == manifest["sha256"]
    assert manifest["sha256"] in SEED.read_text(encoding="utf-8")
    assert manifest["expected"] == {
        "activeCompetitions": 2,
        "activeQuestions": 24,
        "ordinaryParticipants": 2,
        "administratorRoles": 8,
        "completedBattles": 1,
        "deletionTombstones": 1,
        "assessmentItemsPerLanguage": 100,
    }


def test_complete_demonstration_seed_spans_core_lifecycles_and_is_idempotent() -> None:
    sql = COMPLETE_DEMO_SEED.read_text(encoding="utf-8")

    assert "BEGIN;" in sql and "COMMIT;" in sql
    assert "ON CONFLICT" in sql
    assert "generate_series(1, 20)" in sql
    for state in ("ACTIVE", "RESTRICTED", "SUSPENDED", "BANNED", "DELETION_PENDING"):
        assert state in sql
    for state in ("DRAFT", "IN_REVIEW", "APPROVED", "RETIRED"):
        assert state in sql
    for outcome in (
        "ACCOUNT_A_WIN", "ACCOUNT_B_WIN", "DRAW", "NO_CONTEST",
        "DOUBLE_DISQUALIFICATION",
    ):
        assert outcome in sql
    for live_state in (
        "CONNECTING_MEDIA", "NEGOTIATING_COMPETITION", "ACTIVE", "RECOVERING",
    ):
        assert live_state in sql
    assert "minduel.recent_pairing" in sql
    assert "minduel.question_exposure" in sql
    assert "CURRENT_TIMESTAMP" in sql


def test_complete_demonstration_seed_enforces_all_logical_table_coverage() -> None:
    sql = COMPLETE_DEMO_SEED.read_text(encoding="utf-8")

    assert "FROM pg_class relation" in sql
    assert "JOIN pg_namespace namespace" in sql
    assert "relation.relkind IN ('r', 'p')" in sql
    assert "FROM pg_inherits inheritance" in sql
    assert "Complete demonstration seed left logical tables empty" in sql


def test_manifest_describes_the_extended_demonstration_dataset() -> None:
    manifest = json.loads((SEED_DIRECTORY / "manifest.json").read_text(encoding="utf-8"))
    demo = manifest["demonstrationDataset"]

    assert demo == {
        "version": "minduel-complete-demonstration-dataset-v1",
        "file": "006_complete_demonstration_dataset.sql",
        "participants": 20,
        "languages": ["en", "ar"],
        "competitionReleases": 12,
        "managedQuestionVersions": 10,
        "completedBattleScenarios": 8,
        "liveBattleScenarios": 4,
        "logicalTableCoverageGuard": True,
    }


def test_complete_consent_policy_seed_is_bilingual_versioned_and_idempotent() -> None:
    sql = CONSENT_POLICY_SEED.read_text(encoding="utf-8")

    assert "BEGIN;" in sql and "COMMIT;" in sql
    assert "local-2.0.0" in sql
    assert "ON CONFLICT" in sql
    for policy_type in (
        "TERMS",
        "PRIVACY",
        "COMMUNITY_RULES",
        "PROFILING",
        "MATCHING_USE",
        "OPTIONAL_ANALYTICS",
    ):
        assert policy_type in sql
    assert "Affinity Profiling is required" in sql
    assert "Affinity Matching is required" in sql
    assert "هذه الموافقة اختيارية" in sql
