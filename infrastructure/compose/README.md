# Authoritative local Compose stack

`compose.yaml` is the authoritative service definition for the Minduel local stack. It must be combined with exactly one authoritative network overlay: `compose.emulator.yaml` or `compose.lan.yaml`.

For two Android emulators, run from the repository root:

```powershell
py -3 scripts/create_local_env.py --profile emulator
./scripts/start-local.ps1
```

For physical devices on the same trusted LAN, choose the machine's actual private IPv4 address (never `0.0.0.0`):

```powershell
py -3 scripts/create_local_env.py --profile lan --lan-ip 192.168.1.50
# Elevated once; use the same address supplied above.
./scripts/configure-local-hosts.ps1 -Address 192.168.1.50
./scripts/start-local.ps1
```

The lifecycle always combines `compose.yaml` with exactly one reviewed network overlay: `compose.emulator.yaml` or `compose.lan.yaml`. Direct Compose use must likewise pass the matching overlay and `--profile`; the base file alone is not a supported launch command.

The start command validates the environment, renders the Compose model, pulls missing digest/tag-pinned external images, and builds every repository-owned or health-probe-extended image with refreshed base metadata. It then starts the health-gated foundation, reconciles database roles and generated local passwords, lets the single backend instance's configured Flyway apply ordered migrations and record its schema history, applies grants and synthetic seed data after backend readiness, starts the remaining application/observability tier, and rejects the launch unless the exact twelve-service set is running and healthy. Flyway is the sole migration authority; the lifecycle does not replay migration SQL out of band. PostgreSQL entrypoint initialization installs the approved `vector` and `pgcrypto` extensions and the required cluster roles before the backend can start. Runtime Flyway scans all module JARs at `classpath:db/migration`; globally unique versions and the reviewed checksum manifest are verified by `python scripts/verify-database-migrations.py`.

Flyway authenticates as `minduel_migrator`, which owns the local database and application schemas. The ordinary Spring datasource authenticates separately as `minduel_app`; it receives schema usage and bounded table DML but no schema creation, ownership, truncation, role assumption, or destructive DDL capability. The generated migrator and runtime passwords are distinct and are reconciled before backend startup even when an existing PostgreSQL volume is reused.

Run the same fail-closed preflight without starting containers:

```powershell
py -3 scripts/local_stack.py validate
```

This validation fails on a missing variable, invalid profile overlay, unavailable external image, invalid Dockerfile, or failed local image build.

## Health-gated startup

Container creation order is not treated as readiness. Every service has an in-container health check, and each consumer uses `condition: service_healthy` for the dependency whose protocol it consumes.

| Service | Health contract |
|---|---|
| PostgreSQL | authenticated database readiness through `pg_isready` |
| Redis | authenticated `PING` |
| LiveKit | signaling HTTP response on `7880` |
| Coturn | authenticated client-to-client TURN allocation through `turnutils_uclient` |
| Backend | both Spring Boot liveness and readiness endpoints |
| Admin SPA / reverse proxy | local nginx `/healthz` |
| Mailpit | `/readyz` |
| OpenTelemetry Collector | collector `health_check` extension on `13133` |
| Prometheus | `/-/ready` |
| Grafana | `/api/health` |
| Loki | `/ready` |

The health-only BusyBox binary added to otherwise distroless images is copied during an ordinary reproducible image build; startup does not download packages or mutate containers.

### Current Phase 3 exit evidence

Phase 3 is **not yet passed**. On 2026-08-06, both emulator and LAN Compose models rendered successfully, every external/local image built, the guarded clean reset removed only `minduel-local` volumes, all seven foundation services became healthy, coturn passed its authenticated allocation check, and Flyway migrated a clean PostgreSQL volume through V152. Backend startup then failed closed because no authoritative `com.minduel.identity.application.port.ProviderAssertionPort` bean exists. Consequently, backend/admin/Prometheus/Grafana/reverse-proxy could not form an all-healthy twelve-service set, and hostname/device reachability is not recorded as accepted. A permissive synthetic provider is intentionally not installed merely to make health green.

## Failure and resource boundaries

Every service uses the bounded `on-failure:5` policy. Five consecutive process failures leave the container stopped and visible instead of hiding a persistent crash behind an endless restart loop. Each service also has explicit CPU, memory, PID, and `nofile` ceilings. These are local leak detectors, not production capacity settings or performance evidence.

PostgreSQL, Prometheus, Grafana, and Loki use named volumes so normal `stop`/`start` cycles preserve their state. Redis persistence is deliberately disabled (`appendonly no` and `save ""`), so Redis has no misleading durable volume. To delete only this Compose project's named volumes, use the guarded reset:

```powershell
./scripts/reset-local.ps1 --confirm "RESET MINDUEL LOCAL"
```

Without that exact phrase, no volume is deleted. The reset recreates, migrates, seeds, and health-checks the local stack after deletion.

## Local environment

`.env.local.example` documents every required local variable using non-sensitive synthetic defaults. `scripts/create_local_env.py` preserves public identifiers and replaces credential variables with random `local-` values in the ignored repository-root `.env.local`. Run it with `--force` only to intentionally rotate those local credentials.

| Variable | Purpose | Generated as a secret |
|---|---|---|
| `POSTGRES_DB` | Local PostgreSQL database | No |
| `POSTGRES_USER` | Local PostgreSQL role | No |
| `POSTGRES_PASSWORD` | PostgreSQL authentication | Yes |
| `POSTGRES_MIGRATOR_PASSWORD` | Dedicated Flyway migrator authentication | Yes |
| `POSTGRES_RUNTIME_PASSWORD` | Non-DDL backend runtime authentication | Yes |
| `REDIS_PASSWORD` | Redis authentication | Yes |
| `LIVEKIT_API_KEY` | Local LiveKit API key | Yes |
| `LIVEKIT_API_SECRET` | Local LiveKit API secret | Yes |
| `TURN_USERNAME` | Local TURN username | No |
| `TURN_PASSWORD` | Local TURN credential | Yes |
| `BACKEND_SIGNING_KEY` | Local authentication signing material | Yes |
| `REFRESH_HMAC_KEY` | Refresh-token HMAC key | Yes |
| `IDENTITY_HMAC_KEY` | Identity lookup/token HMAC key | Yes |
| `IDENTITY_ENCRYPTION_KEY` | Identity AES-256-GCM key | Yes |
| `LOCAL_PROVIDER_KEY` | Isolated local assertion-provider HMAC key | Yes |
| `GRAFANA_ADMIN_USER` | Local Grafana administrator | No |
| `GRAFANA_ADMIN_PASSWORD` | Local Grafana authentication | Yes |
| `MINDUEL_NETWORK_PROFILE` | Selected `emulator` or `lan` network overlay | No |
| `MINDUEL_LAN_IP` | Exact private host IPv4 used by the LAN overlay | No |

Never commit `.env.local`, copy its values into examples, or reuse its credentials outside this local stack.

## Synthetic local seed

`infrastructure/postgres/seed/001_synthetic_local_seed.sql` runs only after Flyway and grants. It is transactional and idempotent and is not a production migration. Two consecutive applications are covered by a PostgreSQL integration test. It creates:

- seven current policy/consent versions with independently stored English and Arabic text;
- six curated synthetic avatar references and the AliasValidator reserved-name reference set;
- paired English and Arabic ACP-1 local assessment versions, each containing 100 deterministic item IDs, reviewed-language wording, reverse keys, quality values, ten consistency pairs, and exactly 32 bounded weights per item.

Changing an already active assessment pack is intentionally not supported in place. Add a new local semantic version instead.

## Application wiring

The backend container listens internally on `8080`. Its liveness/readiness probes, Prometheus target, and nginx upstream all use that container port, but it has no host binding. Spring receives runtime-only `SPRING_DATASOURCE_*`, dedicated `SPRING_FLYWAY_*`, and standard `SPRING_DATA_REDIS_*` bindings, while the existing `MINDUEL_DATABASE_*` and `MINDUEL_REDIS_*` values remain aligned for validated domain configuration.

The administration nginx container listens internally on `8080`; browsers reach it only through the authoritative TLS edge. The edge binds ports `80` and `443` to the address selected by the active network profile and uses four stable names:

| Name | Route |
|---|---|
| `api.minduel.local` | participant REST API and `/ws` WebSocket upgrade |
| `admin.minduel.local` | administration SPA plus `/v1/`, `/api/`, and `/admin/api/` backend routes |
| `livekit.minduel.local` | client-reachable LiveKit WSS signaling |
| `turn.minduel.local` | client-reachable TURN/TURN-TLS ports (direct to coturn, not HTTP-proxied) |

LiveKit control uses only `http://livekit:7880` inside Compose; clients receive `wss://livekit.minduel.local`. Likewise, backend-to-TURN configuration uses `coturn:3478`, while clients receive the `turn.minduel.local` ICE URLs and injected synthetic credentials. Internal service names must never be returned to clients.

## Device network profiles and fixed ports

| Traffic | Protocol | Fixed host mapping |
|---|---|---|
| TLS edge / LiveKit WSS | TCP | `443 -> reverse-proxy:8443` |
| HTTP redirect | TCP | `80 -> reverse-proxy:8080` |
| LiveKit signaling diagnostic | TCP | `7880 -> livekit:7880` |
| LiveKit RTC fallback | TCP | `7881 -> livekit:7881` |
| LiveKit RTC media | UDP | `7882 -> livekit:7882` |
| TURN | UDP and TCP | `3478 -> coturn:3478` |
| TURN TLS | TCP | `5349 -> coturn:5349` |
| TURN relay allocation | UDP | `49160-49200 -> coturn:49160-49200` |

The emulator overlay binds these mappings only to `127.0.0.1` and tells LiveKit/coturn to advertise the Android emulator host alias `10.0.2.2`. The LAN overlay binds them only to the explicitly supplied `MINDUEL_LAN_IP` and advertises that same address. LiveKit keeps `rtc.use_external_ip: false`; the reviewed `--node-ip` value is deterministic and prevents Docker `172.x` candidates from being presented as the node address.

Coturn still denies loopback, multicast, and broad private ranges. Its only private exceptions are the fixed LiveKit media container `172.31.50.10` and the one advertised emulator/LAN host address supplied by the selected overlay. PostgreSQL, Redis, the backend, admin container, mail capture, OpenTelemetry, Prometheus, Grafana, and Loki have no host-published ports and remain reachable only on their private Docker networks.

The emulator profile needs no inbound Windows firewall rule because every mapping is loopback-only. For the LAN profile, use a trusted Windows `Private` network and add only these scoped inbound rules from an elevated PowerShell window:

```powershell
New-NetFirewallRule -DisplayName 'Minduel Local LAN TCP' -Direction Inbound -Action Allow -Profile Private -Protocol TCP -LocalPort 80,443,3478,5349,7880,7881
New-NetFirewallRule -DisplayName 'Minduel Local LAN UDP' -Direction Inbound -Action Allow -Profile Private -Protocol UDP -LocalPort 3478,7882,49160-49200
```

Do not add router port-forwarding, public-network firewall rules, or rules for PostgreSQL, Redis, backend/admin container ports, mail capture, or observability ports. Remove the two named firewall rules when LAN testing is complete.

Run `py -3 scripts/create-local-tls.py`, then follow `docs/engineering/local-tls.md` to configure names and trust the local CA before starting the stack. Service-to-service traffic remains on the internal application, data, and observability networks; only the media/edge services join the non-internal media bridge and publish profile-controlled ports.
