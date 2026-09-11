import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_initial_production_deployment_disables_registration_and_matching():
    environment = (ROOT / "config/environments/production.env.template").read_text(encoding="utf-8")
    production = (
        ROOT / "backend/application/src/main/resources/application-production.yaml"
    ).read_text(encoding="utf-8")
    schema = json.loads((ROOT / "config/application-config.schema.json").read_text(encoding="utf-8"))
    for variable in ("MINDUEL_PUBLIC_REGISTRATION_ENABLED", "MINDUEL_LIVE_MATCHING_ENABLED"):
        assert f"{variable}=false" in environment
        assert schema["properties"][variable]["enum"] == ["false"]
        assert variable in schema["allOf"][0]["then"]["required"]
    assert "${MINDUEL_PUBLIC_REGISTRATION_ENABLED:false}" in production
    assert "${MINDUEL_LIVE_MATCHING_ENABLED:false}" in production


def test_empty_folder_verifier_is_tag_commit_and_checksum_bound():
    script = (ROOT / "scripts/verify-empty-folder-build.sh").read_text(encoding="utf-8")
    for control in (
        "mktemp -d",
        "git tag -v",
        "git rev-parse",
        "git fsck --full",
        "git archive",
        "sha256sum --check --strict",
        "python tools/dependencies/validate_versions.py",
        "pnpm --dir admin-web install --frozen-lockfile",
        "./scripts/bootstrap.sh",
        "./scripts/build-all.sh",
        "./scripts/lint-all.sh",
        "python -m pytest",
        "./mvnw --batch-mode test",
        "./gradlew --no-daemon test",
        "pnpm --dir admin-web test",
    ):
        assert control in script
