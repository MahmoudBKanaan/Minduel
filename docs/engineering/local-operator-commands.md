# Local operator commands

These five root commands are the supported workstation path. They operate only on the
`minduel-local` Compose project and never delete volumes without the separate reset confirmation.

## Bootstrap once

```sh
make local-bootstrap
```

This verifies every pinned prerequisite, creates the ignored `.env.local`, generates and trusts a
disposable local CA, configures the four `*.minduel.local` hostnames, creates `.venv`, installs the
pinned pnpm/Playwright dependencies, warms Maven dependencies, and resolves Android dependencies.
Changing the hosts file or system trust store may require an elevated shell. For physical devices,
use `make local-bootstrap ARGS="--profile lan --lan-ip 192.168.x.y"`; Android CA installation still
requires the documented device-side trust step.

## Clean-build everything

```sh
make local-build
```

This runs clean backend and Android builds, produces `assembleLocalReviewDebug`, builds the admin
bundle, validates Compose, pulls missing pinned external images, and builds every local image. It
does not use ports 8080 or 8081 on the host.

## Start and inspect

```sh
make local-up
make local-status
make local-logs COMPONENT=backend ARGS="--since 30m --follow"
```

`local-up` preserves existing volumes, reconciles roles/grants, runs Flyway, idempotently applies
the local seed, starts all services, and fails unless readiness succeeds. `local-status` prints
service health, endpoints, non-secret test identity subjects, credential locations, schema/seed
versions, Mailpit, and Grafana. `local-logs` accepts one Compose component or `all` and replaces
every ignored environment value, bearer token, JWT, password, secret, and API key before output.
Grafana is available at `https://grafana.minduel.local/`; it is not exposed directly on a LAN
interface.

The local identities use signed provider assertions rather than stored passwords. Secret key
values remain only in ignored `.env.local` and are never emitted by status or logs.
