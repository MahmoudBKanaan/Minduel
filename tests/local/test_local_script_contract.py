from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_local_scripts_have_required_safety_and_workflow_steps() -> None:
    implementation = (ROOT / "scripts" / "local_stack.py").read_text(encoding="utf-8")
    assert 'ENVIRONMENT = ROOT / ".env.local"' in implementation
    assert 'PROJECT = "minduel-local"' in implementation
    assert 'expected = "RESET MINDUEL LOCAL"' in implementation
    assert '"down", "--volumes", "--remove-orphans"' in implementation
    assert 'compose(profile, "config", "--quiet")' in implementation
    assert 'compose(profile, "build", "--pull", *BUILDABLE_SERVICES)' in implementation
    assert 'compose(profile, "pull", "--policy", "missing", *EXTERNAL_IMAGE_SERVICES)' in implementation
    assert '"--wait-timeout", "300"' in implementation
    assert "ALL_SERVICES" in implementation
    assert "apply_sql" in implementation
    assert "001_synthetic_local_seed.sql" in implementation
    assert "Spring Flyway is the sole migration authority" in implementation
    assert 'glob("*/src/main/resources/db/migration/*.sql")' not in implementation
    assert '"postgres" / "roles.sql"' in implementation
    assert '"init" / "002_roles.sql"' in implementation
    assert '"init" / "003_local_login_roles.sql"' in implementation
    assert implementation.index('"init" / "003_local_login_roles.sql"') < implementation.index("Spring Flyway is the sole migration authority")
    assert "apply_sql_as_migrator" in implementation
    assert "health_checks(values)" in implementation
    assert '"emulator": ROOT / "infrastructure" / "compose" / "compose.emulator.yaml"' in implementation
    assert '"lan": ROOT / "infrastructure" / "compose" / "compose.lan.yaml"' in implementation
    assert '"--profile", profile' in implementation


def test_local_environment_generator_validates_network_profiles_without_rotating_secrets() -> None:
    generator = (ROOT / "scripts" / "create_local_env.py").read_text(encoding="utf-8")
    assert 'choices=("emulator", "lan")' in generator
    assert 'address.is_private' in generator
    assert 'address.is_loopback' in generator
    assert 'existing[name]' in generator


def test_local_tls_material_is_short_lived_ignored_and_documented() -> None:
    generator = (ROOT / "scripts" / "create-local-tls.py").read_text(encoding="utf-8")
    documentation = (ROOT / "docs" / "engineering" / "local-tls.md").read_text(encoding="utf-8")
    gitignore = (ROOT / ".gitignore").read_text(encoding="utf-8")
    assert '"x509", "-req", "-sha256", "-days", "30"' in generator
    assert '"req", "-x509", "-new", "-sha256", "-days", "365"' in generator
    assert 'DNS:api.minduel.local' in generator
    assert 'ca.crt' in generator and 'ca.key' in generator
    assert 'ROOT / "build" / "local-tls"' in generator
    assert "MUST NOT" in documentation
    assert "**/build/" in gitignore or "build/" in gitignore


def test_local_hostname_and_ca_trust_commands_cover_every_edge_name() -> None:
    host_script = (ROOT / "scripts" / "configure-local-hosts.ps1").read_text(encoding="utf-8")
    trust_script = (ROOT / "scripts" / "trust-local-ca.ps1").read_text(encoding="utf-8")
    documentation = (ROOT / "docs" / "engineering" / "local-tls.md").read_text(encoding="utf-8")
    for hostname in (
        "api.minduel.local",
        "admin.minduel.local",
        "livekit.minduel.local",
        "turn.minduel.local",
    ):
        assert hostname in host_script
        assert hostname in documentation
    assert "Cert:\\CurrentUser\\Root" in trust_script
    assert "-AndroidSerial" in documentation


def test_android_local_review_is_tls_only_and_debug_remains_isolated() -> None:
    gradle = (ROOT / "android" / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    manifest = (ROOT / "android" / "app" / "src" / "localReview" / "AndroidManifest.xml").read_text(
        encoding="utf-8"
    )
    security = (
        ROOT / "android" / "app" / "src" / "localReview" / "res" / "xml" / "network_security_config.xml"
    ).read_text(encoding="utf-8")
    assert '.orElse("https://api.minduel.local/")' in gradle
    assert 'android:usesCleartextTraffic="false"' in manifest
    assert '<certificates src="user" />' in security
    assert 'cleartextTrafficPermitted="true"' not in security
    assert 'buildConfigField("String", "API_BASE_URL", "\\"http://10.0.2.2:9000/\\"")' in gradle
