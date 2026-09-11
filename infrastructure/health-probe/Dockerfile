# syntax=docker/dockerfile:1.12
ARG BUSYBOX_IMAGE=docker.io/library/busybox:1.37.0-musl@sha256:222ad6d973c0d198014546a65cd02c5fdedcc172123c5b4c2bf0af636550bd94
ARG BASE_IMAGE=docker.io/library/busybox:1.37.0-musl@sha256:222ad6d973c0d198014546a65cd02c5fdedcc172123c5b4c2bf0af636550bd94

FROM ${BUSYBOX_IMAGE} AS probe

FROM ${BASE_IMAGE}
COPY --from=probe /bin/busybox /health/busybox
