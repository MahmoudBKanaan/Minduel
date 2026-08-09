from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
ADMIN_JAVA = ROOT / "backend/administration/src/main/java/com/minduel/administration"


def test_existing_resource_mutations_require_authoritative_versions() -> None:
    content = (ADMIN_JAVA / "api/AdminContentController.java").read_text(encoding="utf-8")
    moderation = (ADMIN_JAVA / "api/AdminModerationController.java").read_text(encoding="utf-8")
    privacy = (ADMIN_JAVA / "api/AdminPrivacyController.java").read_text(encoding="utf-8")
    configuration = (ADMIN_JAVA / "api/AdminConfigurationController.java").read_text(encoding="utf-8")

    assert content.count("@Min(0) long expectedVersion") >= 6
    assert moderation.count("@Min(0) long expectedVersion") >= 6
    assert privacy.count("@Min(0) long expectedVersion") >= 8
    assert configuration.count("@Min(0) Integer expectedVersion") == 3


def test_conditional_updates_increment_concurrency_tokens() -> None:
    sources = "\n".join(
        (ADMIN_JAVA / relative).read_text(encoding="utf-8")
        for relative in (
            "application/content/AdminContentWorkflowService.java",
            "application/moderation/AdminModerationWorkflowService.java",
            "application/privacy/AdminPrivacyWorkflowService.java",
            "application/configuration/AdminConfigurationWorkflowService.java",
        )
    )
    assert "lock_version=lock_version+1" in sources
    assert "version=version+1" in sources
    assert "version=:expectedVersion" in sources

    migration = (
        ROOT
        / "backend/administration/src/main/resources/db/migration/V162__admin_optimistic_concurrency.sql"
    ).read_text(encoding="utf-8")
    for table in ("competition_version", "question_version", "appeal", "legal_hold"):
        assert f"ALTER TABLE minduel.{table}" in migration
