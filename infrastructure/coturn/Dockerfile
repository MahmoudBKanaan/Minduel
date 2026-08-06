# syntax=docker/dockerfile:1.12
ARG COTURN_IMAGE=docker.io/coturn/coturn:4.17.0-r0@sha256:7df59bcd84800c3978da2dd0d7fb17a8179e77a8bf667f678813120a9f18b094
FROM ${COTURN_IMAGE}

COPY --chown=65532:65532 --chmod=0444 turnserver.container.conf /etc/coturn/turnserver.conf

USER 65532:65532
EXPOSE 3478/tcp 3478/udp 5349/tcp 5349/udp 49160-49200/udp
ENTRYPOINT ["/usr/bin/turnserver"]
CMD ["-c", "/etc/coturn/turnserver.conf"]
