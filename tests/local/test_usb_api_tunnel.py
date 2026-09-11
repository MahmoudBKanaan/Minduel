from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_physical_android_api_uses_tls_usb_reverse_tunnel() -> None:
    gradle = (ROOT / "android/app/build.gradle.kts").read_text(encoding="utf-8")
    launcher = (ROOT / "start-minduel.ps1").read_text(encoding="utf-8")
    compose = (ROOT / "infrastructure/compose/compose.lan.yaml").read_text(encoding="utf-8")

    assert '.orElse("https://api.minduel.local:8443/")' in gradle
    assert 'buildConfigField("String", "API_DNS_OVERRIDE", "\\"127.0.0.1\\"")' in gradle
    assert "'reverse', 'tcp:8443', 'tcp:443'" in launcher
    assert '"127.0.0.1:443:8443/tcp"' in compose


def test_debug_lan_apk_packages_only_the_public_generated_ca() -> None:
    generator = (ROOT / "scripts/create-local-tls.py").read_text(encoding="utf-8")
    security = (
        ROOT / "android/app/src/localLanReview/res/xml/network_security_config.xml"
    ).read_text(encoding="utf-8")

    assert 'shutil.copyfile(OUTPUT / "ca.crt"' in generator
    assert "ca.key" not in security
    assert '<certificates src="@raw/minduel_local_ca" />' in security


def test_proxy_discards_legacy_correlation_ids_before_backend() -> None:
    nginx = (ROOT / "infrastructure/reverse-proxy/nginx.conf").read_text(encoding="utf-8")

    assert "map $http_x_correlation_id $minduel_correlation_id" in nginx
    assert "-7[0-9a-f]{3}-[89ab]" in nginx
    assert "proxy_set_header X-Correlation-Id $minduel_correlation_id;" in nginx
