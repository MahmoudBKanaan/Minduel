# syntax=docker/dockerfile:1.12
ARG COTURN_IMAGE=docker.io/coturn/coturn:4.7.0-r0@sha256:99bf5bf6ab1c119862d0c3d2dfb2bbf805a86a131492cab18c148be64ae7d978
FROM ${COTURN_IMAGE}

COPY --chown=65532:65532 turnserver.container.conf /etc/coturn/turnserver.conf

USER 65532:65532
EXPOSE 3478/tcp 3478/udp 5349/tcp 5349/udp 49160-49200/udp
ENTRYPOINT ["/usr/bin/turnserver"]
CMD ["-c", "/etc/coturn/turnserver.conf"]
