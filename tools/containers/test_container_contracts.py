from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def test_backend_dockerfile_is_layered_java_25_non_root():
    text = (ROOT / "backend/application/Dockerfile").read_text(encoding="utf-8")
    assert "target=/root/.m2" in text
    assert "-Djarmode=tools" in text and "extract --layers" in text
    assert "COPY --from=build" in text
    assert "USER 65532:65532" in text
    assert "EXPOSE 9000" in text
    assert '"-jar", "minduel-application-0.1.0.jar"' in text
    assert "/health-probe/" in text


def test_admin_dockerfile_pins_node_contract_and_unprivileged_runtime():
    text = (ROOT / "admin-web/Dockerfile").read_text(encoding="utf-8")
    assert '"v24.18.0"' in text
    assert "pnpm install --frozen-lockfile" in text
    assert "COPY --from=build" in text
    assert "USER 101:101" in text
    assert "EXPOSE 8080" in text
    assert "src/" not in text.split("FROM ${WEB_RUNTIME_IMAGE} AS runtime", 1)[1]


def test_verification_plan_scans_sboms_read_only_and_signs_digests():
    text = (ROOT / "tools/containers/verify-images.sh").read_text(encoding="utf-8")
    for required in ("trivy image", "syft ", "--read-only", "cosign sign", "crane digest"):
        assert required in text
    assert "--ignore-unfixed" in text
    assert "HIGH,CRITICAL --exit-code 1" in text


def test_livekit_wrapper_is_digest_pinned_audio_only_and_non_root():
    dockerfile = (ROOT / "infrastructure/livekit/Dockerfile").read_text(encoding="utf-8")
    config = (ROOT / "infrastructure/livekit/livekit.container.yaml").read_text(encoding="utf-8")
    assert "livekit-server:v1.13.5@sha256:" in dockerfile
    assert "USER 65532:65532" in dockerfile
    assert "EXPOSE 7880 7881 7882/udp" in dockerfile
    assert 'CMD ["--config", "/etc/livekit/livekit.yaml"]' in dockerfile
    assert "audio/opus" in config and "max_participants: 2" in config
    for forbidden in ("egress:", "ingress:", "recording:", "video/"):
        assert forbidden not in config


def test_coturn_wrapper_is_digest_pinned_authenticated_minimal_and_non_root():
    dockerfile = (ROOT / "infrastructure/coturn/Dockerfile").read_text(encoding="utf-8")
    config = (ROOT / "infrastructure/coturn/turnserver.container.conf").read_text(encoding="utf-8")
    assert "coturn:4.17.0-r0@sha256:" in dockerfile
    assert "USER 65532:65532" in dockerfile
    assert "EXPOSE 3478/tcp 3478/udp 5349/tcp 5349/udp 49160-49200/udp" in dockerfile
    for required in ("lt-cred-mech", "use-auth-secret", "user-quota=", "total-quota=", "stale-nonce=300", "pidfile=/tmp/"):
        assert required in config
    assert "no-auth" not in config


def test_media_images_receive_full_release_verification():
    text = (ROOT / "tools/containers/verify-images.sh").read_text(encoding="utf-8")
    for image in ("LIVEKIT_IMAGE", "COTURN_IMAGE"):
        assert f'${{{image}:?' in text
    for artifact in ("livekit", "coturn"):
        assert f"{artifact}.cdx.json" in text
        assert f"sign_with_key {artifact}" in text
        assert f"sign_keyless {artifact}" in text
        assert f"{artifact}-digest.txt" in text


def test_structure_tests_and_all_environment_templates_are_release_gates():
    text = (ROOT / "tools/containers/verify-images.sh").read_text(encoding="utf-8")
    for artifact in ("backend", "admin-web", "livekit", "coturn"):
        assert f"structure/{artifact}.yaml" in text
    assert "for environment in dev staging production" in text
    assert "tools/config/validate_config.py" in text
