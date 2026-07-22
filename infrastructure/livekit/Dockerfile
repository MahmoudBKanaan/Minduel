# syntax=docker/dockerfile:1.12
ARG LIVEKIT_IMAGE=docker.io/livekit/livekit-server:v1.12.0@sha256:b1281e66e35e8f9749ffbcf0fe6ab4d40d1438aa00f36c2ea7e6975e5e261e2e
FROM ${LIVEKIT_IMAGE}

COPY --chown=65532:65532 livekit.container.yaml /etc/livekit/livekit.yaml

USER 65532:65532
EXPOSE 7880 7881 7882/udp
CMD ["--config", "/etc/livekit/livekit.yaml"]
