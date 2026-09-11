#!/usr/bin/env sh
set -eu

ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
EVIDENCE_DIR=${EVIDENCE_DIR:-"$ROOT/build/evidence/containers"}
: "${JAVA_BUILD_IMAGE:?digest-pinned JAVA_BUILD_IMAGE is required}"
: "${JAVA_RUNTIME_IMAGE:?digest-pinned JAVA_RUNTIME_IMAGE is required}"
: "${NODE_BUILD_IMAGE:?digest-pinned NODE_BUILD_IMAGE is required}"
: "${WEB_RUNTIME_IMAGE:?digest-pinned WEB_RUNTIME_IMAGE is required}"
: "${LIVEKIT_BASE_IMAGE:?digest-pinned LIVEKIT_BASE_IMAGE is required}"
: "${COTURN_BASE_IMAGE:?digest-pinned COTURN_BASE_IMAGE is required}"
: "${BACKEND_IMAGE:?registry backend image reference is required}"
: "${ADMIN_IMAGE:?registry admin image reference is required}"
: "${LIVEKIT_IMAGE:?registry LiveKit image reference is required}"
: "${COTURN_IMAGE:?registry coturn image reference is required}"

for image in "$JAVA_BUILD_IMAGE" "$JAVA_RUNTIME_IMAGE" "$NODE_BUILD_IMAGE" "$WEB_RUNTIME_IMAGE" "$LIVEKIT_BASE_IMAGE" "$COTURN_BASE_IMAGE"; do
  printf '%s\n' "$image" | grep -Eq '@sha256:[0-9a-f]{64}$' || { echo "base image is not digest pinned: $image" >&2; exit 2; }
done

mkdir -p "$EVIDENCE_DIR"

docker buildx build --push --provenance=true --sbom=true \
  --file "$ROOT/backend/application/Dockerfile" \
  --build-arg "JAVA_BUILD_IMAGE=$JAVA_BUILD_IMAGE" \
  --build-arg "JAVA_RUNTIME_IMAGE=$JAVA_RUNTIME_IMAGE" \
  --tag "$BACKEND_IMAGE" "$ROOT/backend"

docker buildx build --push --provenance=true --sbom=true \
  --file "$ROOT/admin-web/Dockerfile" \
  --build-arg "NODE_BUILD_IMAGE=$NODE_BUILD_IMAGE" \
  --build-arg "WEB_RUNTIME_IMAGE=$WEB_RUNTIME_IMAGE" \
  --build-arg "VITE_API_BASE_URL=${VITE_API_BASE_URL:-}" \
  --tag "$ADMIN_IMAGE" "$ROOT"

docker buildx build --push --provenance=true --sbom=true \
  --file "$ROOT/infrastructure/livekit/Dockerfile" \
  --build-arg "LIVEKIT_IMAGE=$LIVEKIT_BASE_IMAGE" \
  --tag "$LIVEKIT_IMAGE" "$ROOT/infrastructure/livekit"

docker buildx build --push --provenance=true --sbom=true \
  --file "$ROOT/infrastructure/coturn/Dockerfile" \
  --build-arg "COTURN_IMAGE=$COTURN_BASE_IMAGE" \
  --tag "$COTURN_IMAGE" "$ROOT/infrastructure/coturn"

backend_digest=$(crane digest "$BACKEND_IMAGE")
admin_digest=$(crane digest "$ADMIN_IMAGE")
livekit_digest=$(crane digest "$LIVEKIT_IMAGE")
coturn_digest=$(crane digest "$COTURN_IMAGE")
backend_ref="$BACKEND_IMAGE@$backend_digest"
admin_ref="$ADMIN_IMAGE@$admin_digest"
livekit_ref="$LIVEKIT_IMAGE@$livekit_digest"
coturn_ref="$COTURN_IMAGE@$coturn_digest"

for ref in "$backend_ref" "$admin_ref" "$livekit_ref" "$coturn_ref"; do
  trivy image --timeout 15m --ignore-unfixed --scanners vuln --pkg-types os,library --severity HIGH,CRITICAL --exit-code 1 "$ref"
done
syft "$backend_ref" -o cyclonedx-json="$EVIDENCE_DIR/backend.cdx.json"
syft "$admin_ref" -o cyclonedx-json="$EVIDENCE_DIR/admin-web.cdx.json"
syft "$livekit_ref" -o cyclonedx-json="$EVIDENCE_DIR/livekit.cdx.json"
syft "$coturn_ref" -o cyclonedx-json="$EVIDENCE_DIR/coturn.cdx.json"

docker pull "$backend_ref"
docker pull "$admin_ref"
docker pull "$livekit_ref"
docker pull "$coturn_ref"
test "$(docker image inspect --format '{{.Config.User}}' "$backend_ref")" = "65532:65532"
test "$(docker image inspect --format '{{.Config.User}}' "$admin_ref")" = "101:101"
test "$(docker image inspect --format '{{.Config.User}}' "$livekit_ref")" = "65532:65532"
test "$(docker image inspect --format '{{.Config.User}}' "$coturn_ref")" = "65532:65532"
container-structure-test test --image "$backend_ref" --config "$ROOT/tools/containers/structure/backend.yaml"
container-structure-test test --image "$admin_ref" --config "$ROOT/tools/containers/structure/admin-web.yaml"
container-structure-test test --image "$livekit_ref" --config "$ROOT/tools/containers/structure/livekit.yaml"
container-structure-test test --image "$coturn_ref" --config "$ROOT/tools/containers/structure/coturn.yaml"
for environment in dev staging production; do
  python "$ROOT/tools/config/validate_config.py" --environment "$environment" \
    --file "$ROOT/config/environments/$environment.env.template"
done
docker run --rm --read-only --tmpfs /tmp:rw,noexec,nosuid --entrypoint java "$backend_ref" -version 2>&1 | grep -Eq 'version "25([."]|$)'
backend_id=$(docker run --detach --read-only --tmpfs /tmp:rw,noexec,nosuid --publish 127.0.0.1::9000 \
  --env SPRING_PROFILES_ACTIVE=container-smoke \
  --env SPRING_AUTOCONFIGURE_EXCLUDE=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration \
  "$backend_ref")
trap 'docker rm -f "$backend_id" >/dev/null 2>&1 || true' EXIT INT TERM
backend_port=$(docker inspect --format '{{(index (index .NetworkSettings.Ports "9000/tcp") 0).HostPort}}' "$backend_id")
for attempt in $(seq 1 30); do curl --fail --silent "http://127.0.0.1:$backend_port/actuator/health/liveness" && break; sleep 2; done
curl --fail --silent "http://127.0.0.1:$backend_port/actuator/health/liveness"
docker rm -f "$backend_id" >/dev/null
trap - EXIT INT TERM
admin_id=$(docker run --detach --read-only --tmpfs /tmp:rw,noexec,nosuid --publish 127.0.0.1::8080 "$admin_ref")
trap 'docker rm -f "$admin_id" >/dev/null 2>&1 || true' EXIT INT TERM
admin_port=$(docker inspect --format '{{(index (index .NetworkSettings.Ports "8080/tcp") 0).HostPort}}' "$admin_id")
for attempt in $(seq 1 20); do curl --fail --silent "http://127.0.0.1:$admin_port/healthz" && break; sleep 1; done
curl --fail --silent "http://127.0.0.1:$admin_port/healthz"
docker rm -f "$admin_id" >/dev/null
trap - EXIT INT TERM

docker run --rm --read-only --tmpfs /tmp:rw,noexec,nosuid "$livekit_ref" --version
livekit_id=$(docker run --detach --read-only --tmpfs /tmp:rw,noexec,nosuid --network none \
  --env 'LIVEKIT_KEYS=ci-key: ci-secret-at-least-32-characters' "$livekit_ref")
trap 'docker rm -f "$livekit_id" >/dev/null 2>&1 || true' EXIT INT TERM
sleep 3
test "$(docker inspect --format '{{.State.Running}}' "$livekit_id")" = "true"
docker rm -f "$livekit_id" >/dev/null
trap - EXIT INT TERM

docker run --rm --read-only --tmpfs /tmp:rw,noexec,nosuid "$coturn_ref" --version
coturn_id=$(docker run --detach --read-only --tmpfs /tmp:rw,noexec,nosuid --network none "$coturn_ref" \
  -c /etc/coturn/turnserver.conf --static-auth-secret=ci-secret-at-least-32-characters --no-tls --no-dtls)
trap 'docker rm -f "$coturn_id" >/dev/null 2>&1 || true' EXIT INT TERM
sleep 3
test "$(docker inspect --format '{{.State.Running}}' "$coturn_id")" = "true"
docker rm -f "$coturn_id" >/dev/null
trap - EXIT INT TERM

if [ -n "${COSIGN_KEY:-}" ]; then
  sign_with_key() {
    name=$1; ref=$2
    cosign sign --yes --key "$COSIGN_KEY" "$ref"
    cosign verify --key "$COSIGN_KEY" "$ref" > "$EVIDENCE_DIR/$name-signature.json"
  }
  sign_with_key backend "$backend_ref"
  sign_with_key admin-web "$admin_ref"
  sign_with_key livekit "$livekit_ref"
  sign_with_key coturn "$coturn_ref"
else
  : "${COSIGN_CERTIFICATE_IDENTITY_REGEXP:?keyless signing requires an identity regexp}"
  : "${COSIGN_CERTIFICATE_OIDC_ISSUER:?keyless signing requires an OIDC issuer}"
  sign_keyless() {
    name=$1; ref=$2
    cosign sign --yes "$ref"
    cosign verify --certificate-identity-regexp "$COSIGN_CERTIFICATE_IDENTITY_REGEXP" --certificate-oidc-issuer "$COSIGN_CERTIFICATE_OIDC_ISSUER" "$ref" > "$EVIDENCE_DIR/$name-signature.json"
  }
  sign_keyless backend "$backend_ref"
  sign_keyless admin-web "$admin_ref"
  sign_keyless livekit "$livekit_ref"
  sign_keyless coturn "$coturn_ref"
fi
printf '%s\n' "$backend_ref" > "$EVIDENCE_DIR/backend-digest.txt"
printf '%s\n' "$admin_ref" > "$EVIDENCE_DIR/admin-web-digest.txt"
printf '%s\n' "$livekit_ref" > "$EVIDENCE_DIR/livekit-digest.txt"
printf '%s\n' "$coturn_ref" > "$EVIDENCE_DIR/coturn-digest.txt"
