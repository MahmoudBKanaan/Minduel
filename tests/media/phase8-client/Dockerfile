FROM golang:1.26-bookworm@sha256:6c5605ab3a9a9fb3c4eafe5b3d63cdbf3881caf113262b67862547b54a9db599

RUN apt-get update \
    && apt-get install -y --no-install-recommends libopus-dev libopusfile-dev libsoxr-dev ca-certificates \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY main.go ./
RUN CGO_ENABLED=1 go build -trimpath -o /usr/local/bin/minduel-phase8-client .

ENTRYPOINT ["/usr/local/bin/minduel-phase8-client"]
