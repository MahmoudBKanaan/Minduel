# syntax=docker/dockerfile:1.12
ARG LIVEKIT_IMAGE=docker.io/livekit/livekit-server:v1.13.5@sha256:3497163e15c48fef6e7830c78716f9e9d5edc28abf7aa90b61c86e93bbc306b1
FROM ${LIVEKIT_IMAGE}

COPY --chown=65532:65532 --chmod=0444 livekit.container.yaml /etc/livekit/livekit.yaml

USER 65532:65532
EXPOSE 7880 7881 7882/udp
CMD ["--config", "/etc/livekit/livekit.yaml"]
