from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def source(path: str) -> str:
    return (ROOT / path).read_text(encoding="utf-8")


def test_clean_clone_runner_covers_all_acceptance_surfaces() -> None:
    runner = source("scripts/run_clean_clone_readiness.py")
    for stage in ("dependencies", "source", "static", "unit", "integration", "infrastructure", "security", "local-e2e"):
        assert f'"{stage}"' in runner
    assert "cleanCloneVerified" in runner
    assert "candidateCommit" in runner
    assert "build/clean-clone-ci" in runner
    assert "shutil.copytree(ci_evidence" in runner


def test_readiness_bundle_contains_required_provenance() -> None:
    collector = source("scripts/local_readiness_evidence.py")
    for field in ("commitId", "toolVersions", "imageDigests", "configurationSha256", "migrationVersion", "seedVersion", "testReports", "snapshots", "knownLimitations"):
        assert f'"{field}"' in collector


def test_manual_acceptance_uses_exact_local_build_artifact_without_building() -> None:
    acceptance = source("scripts/manual_two_device_acceptance.py")
    assert "build/local-build/artifacts.json" in acceptance
    assert "APK differs from the artifact produced by local-build" in acceptance
    assert '"adb", "-s", serial, "install"' in acceptance
    assert "gradlew" not in acceptance
    assert "exactly two authorized devices" in acceptance


def test_make_exposes_readiness_commands() -> None:
    makefile = source("Makefile")
    for target in ("local-clean-clone-test:", "local-readiness-evidence:", "local-two-device-acceptance:"):
        assert target in makefile
