import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
WORKFLOWS = (
    "00-repository-policy.yml",
    "01-contracts.yml",
    "02-backend-static.yml",
    "03-android-static.yml",
    "04-admin-static.yml",
    "05-unit.yml",
    "06-integration.yml",
    "07-contract.yml",
    "08-security.yml",
    "09-build.yml",
    "10-sbom-provenance.yml",
    "11-staging-deploy.yml",
    "12-staging-e2e.yml",
    "13-performance-smoke.yml",
    "14-dast.yml",
    "15-release-gates.yml",
    "16-production-canary.yml",
)


def text(name: str) -> str:
    return (ROOT / ".github/workflows" / name).read_text(encoding="utf-8")


def test_numbered_workflows_pin_actions_and_use_least_privilege():
    for name in WORKFLOWS:
        workflow = text(name)
        assert "permissions:\n  contents: read" in workflow
        if name not in {"10-sbom-provenance.yml", "11-staging-deploy.yml", "13-performance-smoke.yml", "14-dast.yml", "15-release-gates.yml", "16-production-canary.yml"}:
            assert "id-token: write" not in workflow
        assert "secrets." not in workflow
        assert "persist-credentials: false" in workflow
        for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", workflow):
            assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action), (name, action)


def test_numbered_workflows_have_timeouts_concurrency_and_bounded_evidence():
    for name in WORKFLOWS:
        workflow = text(name)
        assert "concurrency:" in workflow
        assert "cancel-in-progress:" in workflow
        assert len(re.findall(r"timeout-minutes: [1-9][0-9]*", workflow)) >= 2
        assert "actions/upload-artifact@" in workflow
        assert "retention-days: 30" in workflow
        assert "if: always()" in workflow


def test_numbered_workflows_propagate_failures_without_soft_failure():
    for name in WORKFLOWS:
        workflow = text(name)
        assert "continue-on-error" not in workflow
        assert re.search(r"(?m)^\s+needs: \[[^]]+\]$", workflow)
        assert "result }}" in workflow
        assert 'test "${RESULT}" =' in workflow


def test_repository_policy_contracts_and_backend_have_required_controls():
    repository = text("00-repository-policy.yml")
    for control in ("test_repository_layout.py", "validate_traceability.py", "scan_prohibited_components.py", "verify-no-ai-scoring.py", "verify-no-scope-expansion.py", "validate_versions.py", "check_eol.py", "--scanners license"):
        assert control in repository
    contracts = text("01-contracts.yml")
    for control in ("check_schema", "openapi-quality-gate.ps1", "verify-contract-implementation.py", "build/generated/openapi", "tests/contracts"):
        assert control in contracts
    backend = text("02-backend-static.yml")
    for control in ("compile", "spotless:check", "checkstyle:check", "spotbugs:check", "forbiddenapis:check", "ModuleBoundaryTest"):
        assert control in backend


def test_backend_static_workflow_policy_is_explicit():
    backend = text("02-backend-static.yml")
    for control in ("permissions:\n  contents: read", "timeout-minutes:", "retention-days: 30", "needs: [backend-static]", 'test "${RESULT}" = success'):
        assert control in backend
    for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", backend):
        assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action)


def test_android_and_admin_static_controls_are_complete():
    android = text("03-android-static.yml")
    for control in ("projects dependencies", "compileProductionDebugKotlin", "lintProductionDebug", "detekt", "buildHealth", "validateManifests", "processProductionDebugMainManifest"):
        assert control in android
    admin = text("04-admin-static.yml")
    for control in ("pnpm install --frozen-lockfile", "pnpm typecheck", "eslint . --max-warnings=0", "prettier --check", "pnpm audit --audit-level high"):
        assert control in admin


def test_admin_static_workflow_policy_is_explicit():
    admin = text("04-admin-static.yml")
    for control in ("permissions:\n  contents: read", "timeout-minutes:", "retention-days: 30", "needs: [admin-static]", 'test "${RESULT}" = success'):
        assert control in admin
    for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", admin):
        assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action)


def test_unit_workflow_runs_native_suites_with_coverage():
    unit = text("05-unit.yml")
    for control in ("jacoco-maven-plugin:0.8.13", "createDebugUnitTestCoverageReport", "createProductionDebugUnitTestCoverageReport", "pnpm test:coverage", "needs: [backend-unit, android-unit, admin-unit]"):
        assert control in unit


def test_unit_workflow_policy_is_explicit():
    unit = text("05-unit.yml")
    for control in ("permissions:\n  contents: read", "timeout-minutes:", "retention-days: 30", "needs: [backend-unit, android-unit, admin-unit]", 'test "${RESULT}" = success'):
        assert control in unit
    for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", unit):
        assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action)


def test_integration_workflow_covers_required_adapters_and_services():
    integration = text("06-integration.yml")
    for control in ("redis:8.8@sha256:", "-Pdatabase-integration", "PostgreSQL, pgvector, Flyway and outbox", "RedisRateLimiterTest", "Identity*Test", "*PushToken*Test", "LiveKit*Test"):
        assert control in integration


def assert_explicit_workflow_policy(name: str, needs: str) -> None:
    workflow = text(name)
    for control in ("permissions:\n  contents: read", "timeout-minutes:", "retention-days: 30", f"needs: [{needs}]", 'test "${RESULT}" = success'):
        assert control in workflow
    for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", workflow):
        assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action)


def test_integration_workflow_policy_is_explicit():
    assert_explicit_workflow_policy("06-integration.yml", "backend-integration")


def test_runtime_contract_workflow_policy_is_explicit():
    assert_explicit_workflow_policy("07-contract.yml", "runtime-contract")


def test_runtime_contract_workflow_runs_required_compatibility_suites():
    contract = text("07-contract.yml")
    for control in ("*ApiTest,*WebSocket*Test", "check_generated_client_drift.mjs", "check-generated-client.mjs"):
        assert control in contract


def test_security_workflow_has_all_static_scan_classes():
    security = text("08-security.yml")
    for control in ("semgrep scan", "trivy fs", "gitleaks/gitleaks-action@", "checkov --directory infrastructure", "Malicious-package controls", "trivy image", "mobsfscan android"):
        assert control in security


def test_security_workflow_policy_is_explicit():
    assert_explicit_workflow_policy("08-security.yml", "security")


def test_tagged_build_workflow_policy_is_explicit():
    assert_explicit_workflow_policy("09-build.yml", "build")


def test_tagged_build_creates_required_release_artifacts():
    build = text("09-build.yml")
    for control in ('tags: ["v*"]', "backend-image.tar.gz", "admin-web-image.tar.gz", "bundleProductionDebug", "assembleProductionDebug", "source-commit.txt"):
        assert control in build


def test_provenance_uses_exact_build_and_keyless_signing():
    provenance = text("10-sbom-provenance.yml")
    for control in ("workflow_run:", "tagged-build-artifacts", "--format cyclonedx", "--format spdx-json", "SHA256SUMS", "https://slsa.dev/provenance/v1", "cosign sign-blob", "id-token: write"):
        assert control in provenance
    assert "secrets." not in provenance


def test_provenance_workflow_policy_is_explicit():
    provenance = text("10-sbom-provenance.yml")
    for control in ("permissions:\n  contents: read\n  actions: read\n  id-token: write", "timeout-minutes:", "retention-days: 30", "needs: [provenance]", 'test "${RESULT}" = success'):
        assert control in provenance
    for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", provenance):
        assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action)


def test_staging_deployment_workflow_policy_is_explicit():
    staging = text("11-staging-deploy.yml")
    for control in ("permissions:\n  contents: read\n  id-token: write", "environment: staging", "timeout-minutes:", "retention-days: 30", "needs: [deploy]", 'test "${RESULT}" = success'):
        assert control in staging
    for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", staging):
        assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action)


def test_staging_deploy_plans_applies_and_verifies_exact_digests():
    staging = text("11-staging-deploy.yml")
    for control in ("terraform -chdir=\"${TF_ROOT}\" plan", "opa eval --fail", "Apply approved staging plan", "@sha256:", "output -raw backend_image", "output -raw admin_image"):
        assert control in staging


def test_staging_e2e_covers_required_journeys():
    e2e = text("12-staging-e2e.yml")
    for control in ("BattleWebSocketTwoClientIntegrationTest", "minduel.e2e.languages=en,ar", ":feature:privacy:testDebugUnitTest", ":feature:safety:testDebugUnitTest", "auth-required-localisation.test.tsx", "report-reasons-localisation.test.ts", "pnpm test:e2e"):
        assert control in e2e


def test_staging_e2e_workflow_policy_is_explicit():
    assert_explicit_workflow_policy("12-staging-e2e.yml", "staging-e2e")


def test_performance_smoke_workflow_policy_is_explicit():
    performance = text("13-performance-smoke.yml")
    for control in ("permissions:\n  contents: read\n  id-token: write", "timeout-minutes:", "retention-days: 30", "needs: [performance-smoke]", 'test "${RESULT}" = success'):
        assert control in performance
    for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", performance):
        assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action)


def test_performance_smoke_is_bounded_and_checks_regression_and_resources():
    performance = text("13-performance-smoke.yml")
    for control in ("--rps 5", "--duration 60", "--concurrency 2", "--baseline-p95", "resources.json", "max < 0.90"):
        assert control in performance


def test_dast_is_staging_only_bounded_and_fail_closed():
    dast = text("14-dast.yml")
    for control in ("environment: staging-dast", "validate_dast_target.py", "MINDUEL_DAST_APPROVED", "@sha256:", "run_staging_dast.py", "evaluate_security_findings.py"):
        assert control in dast


def test_dast_workflow_policy_is_explicit():
    dast = text("14-dast.yml")
    for control in ("permissions:\n  contents: read\n  id-token: write", "timeout-minutes:", "retention-days: 30", "needs: [dast]", 'test "${RESULT}" = success'):
        assert control in dast
    for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", dast):
        assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action)


def test_release_gate_workflow_policy_is_explicit():
    assert_explicit_workflow_policy("15-release-gates.yml", "release-gates")
    assert "permissions:\n  contents: read\n  actions: read" in text("15-release-gates.yml")


def test_release_gate_validates_every_required_record():
    release = text("15-release-gates.yml")
    for control in ("evidence_run_ids", "capacity_report_path", "gh run download", "verify_data_safety.py", "verify_production_safety_features.py", "verify_launch_operations.py", "verify-release-config.py", "verify-evidence-freshness.py", "validate_capacity_report.py", "capacity-gate.yaml", "validate_release_candidate.py", "release-gates.yaml", "defects.yaml", "release-approvals.yaml", "store-metadata.yaml", "write_evidence_manifest.py", "create-release-evidence-pack.py", "evaluate-release-gates.py", "cosign sign-blob"):
        assert control in release


def test_production_canary_preserves_digest_and_rolls_back():
    canary = text("16-production-canary.yml")
    for control in ("environment: production", "15 Release Gates:success", "section-40-gate-evaluation.json", "cosign verify-blob", ".artifactDigests.backend == $digest", "contains($digest)", "target-size=10%", "Canary smoke and observation window", "Promote candidate", "if: failure()", "rollback_template"):
        assert control in canary


def test_production_canary_workflow_policy_is_explicit():
    canary = text("16-production-canary.yml")
    for control in ("permissions:\n  contents: read\n  actions: read\n  id-token: write", "timeout-minutes:", "retention-days: 30", "needs: [canary]", 'test "${RESULT}" = success'):
        assert control in canary
    for action in re.findall(r"(?m)^\s*- uses:\s+([^\s#]+)", canary): assert re.fullmatch(r"[^@]+@[0-9a-f]{40}", action)


def test_reusable_workflows_centralize_toolchain_security():
    for name in ("reusable-java.yml", "reusable-android.yml", "reusable-node.yml", "reusable-terraform.yml", "reusable-container-signing.yml", "reusable-evidence-upload.yml"):
        workflow = text(name); assert "workflow_call:" in workflow; assert "persist-credentials: false" in workflow; assert "timeout-minutes:" in workflow
    caller = text("ci-reusable.yml")
    for name in ("reusable-java.yml", "reusable-android.yml", "reusable-node.yml", "reusable-terraform.yml"): assert name in caller


def test_cache_review_oidc_and_release_manifest_policies_exist():
    assert (ROOT / ".github/CODEOWNERS").is_file(); assert (ROOT / ".github/rulesets/main.json").is_file(); assert (ROOT / ".github/rulesets/release-tags.json").is_file()
    cache=(ROOT / "config/ci/cache-policy.yaml").read_text(encoding="utf-8")
    for control in ("pom.xml", "verification-metadata.xml", "pnpm-lock.yaml", ".terraform.lock.hcl", "local.properties", "*.jks", "test-personal-data"): assert control in cache
    manifest=text("10-sbom-provenance.yml")
    for control in ("create_release_manifest.py", "build/release-manifest.json", "cosign sign-blob"): assert control in manifest
    review=text("review-policy.yml")
    for control in ("pull-requests: read", "required=1", "required=2", "reviews", "APPROVED"): assert control in review
    identity=(ROOT / "infrastructure/terraform/modules/ci-identity/main.tf").read_text(encoding="utf-8")
    for control in ("refs/tags/v", "assertion.environment", "require_protected_release_tag"): assert control in identity


def test_managed_signing_uses_oidc_and_never_caches_keys():
    signing=text("reusable-container-signing.yml")
    for control in ("id-token: write", "environment: release-signing", "gcloud secrets versions access", "cosign sign --yes", "jarsigner", "android-upload-certificate.pem", "rm -f"): assert control in signing
    assert "secrets." not in signing


def test_promotion_uses_staging_digest_without_rebuild():
    canary=text("16-production-canary.yml")
    for control in ("staging_deploy_run_id", "staging-deployment-evidence", "endswith($digest)", "contains($digest)"): assert control in canary
    assert "docker build" not in canary


def test_canary_thresholds_are_all_rollback_gates():
    evaluator=(ROOT / "tools/release/evaluate_canary.py").read_text(encoding="utf-8")
    for control in ("healthy", "errorRate", "apiLatencyP95Ms", "battleIntegrityFailures", "mediaJoinP95Ms"): assert control in evaluator
    assert "evaluate_canary.py" in text("16-production-canary.yml")


def test_emergency_patch_is_incident_bound_restricted_and_verified():
    emergency=text("emergency-patch.yml")
    for control in ("INC-[0-9]", "production-emergency", "wc -l", "db/migration", "16-production-canary.yml", "Full post-deployment verification", "retrospective_url", "retention-days: 90"): assert control in emergency


def test_release_candidate_pipeline_is_nonproduction_and_preserves_evidence():
    candidate=text("release-candidate.yml")
    for control in ('tags: ["rc-*"]', "git tag -v", "release-candidate-nonproduction", "scripts/local-ci.sh --profile full", "complete-release-candidate-evidence", "retention-days: 90"): assert control in candidate
