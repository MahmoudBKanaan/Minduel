# Authoritative local Compose stack

`compose.yaml` is the only authoritative definition of the Minduel local stack. Local lifecycle scripts, source verification, and infrastructure tests must reference this file directly; additional Compose files are not part of the supported local topology.

From the repository root, run:

```powershell
py -3 scripts/create_local_env.py
./scripts/start-local.ps1
```

The start command validates the environment, renders the Compose model, explicitly builds `minduel/backend:0.1.0-local` and `minduel/admin-web:0.1.0-local`, starts dependencies, applies local migrations and synthetic seed data, then starts and health-checks the application services.

## Local environment

`.env.local.example` documents every required local variable using non-sensitive synthetic defaults. `scripts/create_local_env.py` preserves public identifiers and replaces credential variables with random `local-` values in the ignored repository-root `.env.local`. Run it with `--force` only to intentionally rotate those local credentials.

| Variable | Purpose | Generated as a secret |
|---|---|---|
| `POSTGRES_DB` | Local PostgreSQL database | No |
| `POSTGRES_USER` | Local PostgreSQL role | No |
| `POSTGRES_PASSWORD` | PostgreSQL authentication | Yes |
| `REDIS_PASSWORD` | Redis authentication | Yes |
| `LIVEKIT_API_KEY` | Local LiveKit API key | Yes |
| `LIVEKIT_API_SECRET` | Local LiveKit API secret | Yes |
| `TURN_USERNAME` | Local TURN username | No |
| `TURN_PASSWORD` | Local TURN credential | Yes |
| `BACKEND_SIGNING_KEY` | Local authentication signing material | Yes |
| `GRAFANA_ADMIN_USER` | Local Grafana administrator | No |
| `GRAFANA_ADMIN_PASSWORD` | Local Grafana authentication | Yes |

Never commit `.env.local`, copy its values into examples, or reuse its credentials outside this local stack.

## Application wiring

The backend container listens on `8080`. Its published port, readiness probe, Prometheus target, and nginx upstream all use that same container port. Spring receives standard `SPRING_DATASOURCE_*` and `SPRING_DATA_REDIS_*` bindings, while the existing `MINDUEL_DATABASE_*` and `MINDUEL_REDIS_*` values remain aligned for validated domain configuration.

The administration nginx container listens on `8080` and remains available at `127.0.0.1:4173` for explicitly permitted browser tooling. The authoritative TLS edge listens on loopback ports `80` and `443` and uses four stable names:

| Name | Route |
|---|---|
| `api.minduel.local` | participant REST API and `/ws` WebSocket upgrade |
| `admin.minduel.local` | administration SPA plus `/v1/`, `/api/`, and `/admin/api/` backend routes |
| `livekit.minduel.local` | client-reachable LiveKit WSS signaling |
| `turn.minduel.local` | client-reachable TURN/TURN-TLS ports (direct to coturn, not HTTP-proxied) |

LiveKit control uses only `http://livekit:7880` inside Compose; clients receive `wss://livekit.minduel.local`. Likewise, backend-to-TURN configuration uses `coturn:3478`, while clients receive the `turn.minduel.local` ICE URLs and injected synthetic credentials. Internal service names must never be returned to clients.

Run `py -3 scripts/create-local-tls.py`, then follow `docs/engineering/local-tls.md` to configure names and trust the local CA before starting the stack. Service-to-service traffic remains on the internal application, data, and observability networks; a separate non-internal `host-access` bridge exists only so Docker Desktop can honor explicitly loopback-bound host ports.
