from __future__ import annotations

import importlib.util
from pathlib import Path
import sys


ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))


def load(name: str, path: str):
    spec = importlib.util.spec_from_file_location(name, ROOT / path)
    assert spec and spec.loader
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def test_make_exposes_the_five_authoritative_operator_commands() -> None:
    makefile = (ROOT / "Makefile").read_text(encoding="utf-8")
    for target in ("local-bootstrap", "local-build", "local-up", "local-status", "local-logs"):
        assert f"{target}:" in makefile
    assert "scripts/local_bootstrap.py" in makefile
    assert "scripts/local_build.py" in makefile
    assert "scripts/local_stack.py start" in makefile
    assert "scripts/local_stack.py status" in makefile
    assert "scripts/local_logs.py" in makefile


def test_bootstrap_covers_prerequisites_secrets_dns_tls_and_dependencies() -> None:
    source = (ROOT / "scripts/local_bootstrap.py").read_text(encoding="utf-8")
    for required in (
        "bootstrap.py", "generate_local_environment", "create-local-tls.py",
        "configure-local-hosts.ps1", "trust-local-ca.ps1", "bootstrap_python.py",
        "--frozen-lockfile", "playwright", "dependency:go-offline", "dependencies",
    ):
        assert required in source
    assert ".env.local" in (ROOT / ".gitignore").read_text(encoding="utf-8")


def test_clean_build_covers_every_deliverable_and_container_image() -> None:
    source = (ROOT / "scripts/local_build.py").read_text(encoding="utf-8")
    for required in ("clean", "package", "assembleLocalReviewDebug", "pnpm", "build", "local_stack.py", "validate"):
        assert required in source


def test_start_reconciles_existing_grants_before_backend_and_then_seeds() -> None:
    source = (ROOT / "scripts/local_stack.py").read_text(encoding="utf-8")
    first_grant = source.index('apply_sql(ROOT / "infrastructure" / "postgres" / "roles.sql"')
    backend_start = source.index('compose(profile, "up", "-d", "--wait", "--wait-timeout", "300", *BACKEND_SERVICE)')
    seed = source.index("for seed_file in sorted")
    assert first_grant < backend_start < seed
    assert "health_checks(values)" in source
    assert 'parse_compose_records(compose_output(profile, "ps", "--format", "json"))' in source
    identity_seed = (ROOT / "infrastructure/postgres/seed/003_local_identities.sql").read_text(encoding="utf-8")
    assert "ON CONFLICT (id) DO UPDATE SET" in identity_seed


def test_status_reports_required_urls_identities_versions_and_health() -> None:
    source = (ROOT / "scripts/local_stack.py").read_text(encoding="utf-8")
    for required in (
        "participantApi", "adminSpa", "mailCapture", "grafana", "testIdentities",
        "local-participant-1", "local-content-editor", "schemaVersion",
        "seededContentVersion", "backendReadiness", "healthyContainers",
    ):
        assert required in source
    assert "GRAFANA_ADMIN_PASSWORD in ignored .env.local" in source
    assert 'values["GRAFANA_ADMIN_PASSWORD"]' not in source


def test_logs_redact_exact_secrets_and_common_credential_shapes() -> None:
    local_logs = load("local_logs", "scripts/local_logs.py")
    values = {
        "POSTGRES_PASSWORD": "local-postgres-value",
        "BACKEND_SIGNING_KEY": "local-signing-value",
    }
    line = (
        "password=local-postgres-value Authorization: Bearer abc.def.ghi "
        "api_key=local-signing-value"
    )
    rendered = local_logs.redact(line, values)
    assert "local-postgres-value" not in rendered
    assert "local-signing-value" not in rendered
    assert "abc.def.ghi" not in rendered
    assert "[REDACTED" in rendered


def test_grafana_is_reachable_through_the_private_reverse_proxy_boundary() -> None:
    proxy = (ROOT / "infrastructure/reverse-proxy/nginx.conf").read_text(encoding="utf-8")
    compose = (ROOT / "infrastructure/compose/compose.yaml").read_text(encoding="utf-8")
    assert "server_name grafana.minduel.local" in proxy
    assert "proxy_pass http://grafana:3000" in proxy
    assert "location ^~ /actuator/health" in proxy
    assert "grafana: {condition: service_healthy}" in compose
    assert "observability: {}" in compose
    for source_path in (
        "scripts/local_bootstrap.py", "scripts/configure-local-hosts.ps1", "scripts/create-local-tls.py"
    ):
        assert "grafana.minduel.local" in (ROOT / source_path).read_text(encoding="utf-8")
