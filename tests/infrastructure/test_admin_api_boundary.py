from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_admin_web_owns_only_admin_api_proxy_routes() -> None:
    nginx = (ROOT / "admin-web/container/nginx.conf").read_text(encoding="utf-8")

    assert "location /admin/v1/" in nginx
    assert "location /admin-api/" in nginx
    assert "location = /v1/status" in nginx
    assert "http://backend:9000" in nginx
    assert "location /v1/" not in nginx
    assert "location /ws" not in nginx
    assert "proxy_hide_header Set-Cookie" in nginx
    assert "map $http_x_correlation_id $minduel_correlation_id" in nginx
    assert "X-Correlation-Id $minduel_correlation_id" in nginx


def test_public_origins_cannot_cross_api_boundaries() -> None:
    nginx = (ROOT / "infrastructure/reverse-proxy/nginx.conf").read_text(encoding="utf-8")
    api_server = nginx.split("server_name api.minduel.local;", 1)[1].split("server_name admin.minduel.local;", 1)[0]
    admin_server = nginx.split("server_name admin.minduel.local;", 1)[1].split("server_name livekit.minduel.local;", 1)[0]

    assert "location ^~ /admin/" in api_server
    assert "return 404" in api_server
    assert "location ^~ /v1/" in api_server
    assert "location ^~ /v1/" not in admin_server
    assert "proxy_pass http://admin-web:8080" in admin_server
