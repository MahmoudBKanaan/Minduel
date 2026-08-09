# Local LiveKit and TURN room-service readiness

This document is the implementation evidence for local-readiness items 180–199. It applies only to the self-hosted local media plane; participant audio remains LiveKit/WebRTC-only.

| Item | Local implementation |
|---|---|
| 180 | LiveKit Server `1.13.5` is built from `sha256:3497163e15c48fef6e7830c78716f9e9d5edc28abf7aa90b61c86e93bbc306b1`; Coturn `4.17.0-r0` is pinned to `sha256:7df59bcd84800c3978da2dd0d7fb17a8179e77a8bf667f678813120a9f18b094`. The Compose/infrastructure test rejects drift. |
| 181 | `infrastructure/livekit/livekit.local.yaml` is the reviewed single-node local policy: signaling `7880`, RTC TCP `7881`, RTC UDP `7882`, deterministic overlay-provided node IP, no external-IP discovery, explicit room creation, two participants, Opus audio only, 60-second empty timeout, 20-second departure timeout, info logging, and no ingress/egress/SIP/recording. Redis routing is deliberately disabled for the one-node local server. |
| 182 | `ConfiguredLiveKitCredentialSource` loads the API key/secret, internal HTTP control URL, client WS/WSS signaling URL, and TURN/TURN-TLS ICE servers from validated `RuntimeProperties`. The secret is never included in participant responses or logs. |
| 183 | The backend pins the official `io.livekit:livekit-server:0.14.0` JVM SDK. Its optional incompatible logging interceptor is excluded; Maven convergence and duplicate-class enforcement remain enabled. |
| 184 | `OfficialLiveKitRoomServiceGateway` calls `RoomServiceClient.createRoom` before the application records the room locally. It sends the battle ID as metadata and enforces the same timeouts and two-participant limit as the server config. HTTP/network/malformed-response failures fail closed. Auto-creation remains disabled. |
| 185 | Participant revocation calls the official Room Service `removeParticipant` API before local grant state is cleared. A missing participant is treated as the already-revoked idempotent outcome; other control-plane failures fail closed. |
| 186 | Battle media closure calls the official Room Service `deleteRoom` API before the durable binding is marked closed. A missing room is treated as the already-closed idempotent outcome; other failures fail closed. |
| 187 | `LiveKitRoomReconciler` runs at `ApplicationReadyEvent`, lists rooms through the official SDK, compares them with open durable bindings for media-eligible battles, recreates missing rooms, and deletes orphaned or metadata-mismatched Minduel rooms. It does not touch unmanaged rooms. |
| 188 | Migration `V157__durable_livekit_media_bindings.sql` stores cryptographically random opaque room (`mr_…`) and participant (`mp_…`) identifiers. Database keys and foreign keys bind each identity to exactly one battle, account, and seat; identifiers contain no UUID or seat data. |
| 189 | `IssueMediaGrantUseCase` issues a grant only after the reservation-created battle exists, the account is an exact non-departed participant, its current session matches, the battle is in a post-acceptance media-eligible state, the account remains eligible, and the protocol is supported. Grants are room-scoped, nonce-protected, and expire after 120 seconds. |
| 190 | LiveKit JWTs permit room join, microphone publication, and audio subscription only. They deny video/screen sources, data publication, metadata updates, room administration/creation/recording, ingress, hidden, recorder, and access to any other room. |
| 191 | Every initial, idempotent, expired-token, and post-revocation reconnect request re-runs current account eligibility, battle state, participant membership/departure, participant session, and protocol checks before a token is returned. A successful reauthorization clears the durable revocation marker; ineligible reconnects fail closed. |
| 192 | Self-hosted LiveKit posts `participant_joined`, `participant_left`, `track_published`, and `room_finished` events to `/internal/livekit/webhook`. `LiveKitWebhookService` uses the official SDK `WebhookReceiver`, verifying the authorization JWT and its SHA-256 body binding before resolving any opaque identifiers or mutating state. |
| 193 | Participant-authenticated control commands can mark only control readiness. Media readiness is rejected on that boundary and can be applied only by signature-verified LiveKit presence/audio events mapped through the durable room/participant binding. A LiveKit leave or room-finished event removes confirmed media readiness. |
| 194 | Android grant responses project the client-reachable `turn:`/`turns:` URL list with username and credential. The current static long-term credentials are accepted only when the Spring `local` or `test` profile is active; non-local resolution fails closed. |
| 195 | `scripts/verify_media_paths.py` records per-device emulator and LAN evidence for LiveKit UDP, RTC/TCP, authenticated TURN/UDP, TURN/TCP and TURN/TLS. Both topology runs are mandatory and write ignored JSON under `build/local-media`; these checks supplement rather than replace the two-device audio battle acceptance. |
| 196 | Each Android media session creates an ephemeral P-256 ECDH key pair. The backend creates a fresh ephemeral P-256 key pair per envelope, derives an AES-256 wrapping key with HKDF-SHA-256 and a random salt, and encrypts the battle key with AES-GCM. Version, battle, account, and client-key fingerprint are authenticated as additional data. Android decrypts the envelope and supplies the recovered shared key to LiveKit's `BaseKeyProvider`; no client string is hashed into an encryption key. |
| 197 | The authenticated participant REST endpoint is the only place that returns the room token, ICE credentials, or E2EE envelope. It resolves identity from the bearer-token actor context and verifies exact battle membership, participant session, live eligibility, battle state, and protocol. WebSocket events announce only that a grant is available and contain no token, room, ICE, or key material. |
| 198 | Plaintext battle keys, ECDH secrets, derived wrapping keys, and Android media keys are memory-only. Temporary byte arrays are zeroed after use; battle termination removes and zeroes the server key; Android disconnect overwrites registered LiveKit key providers, zeroes retained key bytes, drops the ephemeral private key, and releases the room. Tests prove cross-account/battle/key substitution fails, termination rotates the key, and a restarted eligible client can recover the still-live battle key using a new key pair while an ineligible reconnect remains denied. Secret-bearing DTOs have redacted string forms. |
| 199 | The client publishes microphone audio only and starts with both audio and video disabled until the battle flow explicitly enables the microphone. WebRTC echo cancellation, noise suppression, automatic gain control, and high-pass filtering are enabled; LiveKit publication uses Opus voice settings with DTX and RED. The server codec allow-list contains only `audio/opus`, the application policy requires mono voice audio, grants deny recording/ingress administration, and the Compose topology has no egress, ingress, recording, or transcription service. |

## Address boundary

- Backend control: `http://livekit:7880` inside the Compose application network.
- Participant signaling: `wss://livekit.minduel.local` through the reverse proxy.
- ICE: host-reachable `turn:` and `turns:` URLs for `turn.minduel.local` with credentials loaded from the ignored local environment file.

The internal Docker service name is never returned as a participant signaling or ICE address.

## Verification

From `backend` using JDK 25:

```powershell
.\mvnw -pl battle,application -am '-Dtest=OfficialLiveKitRoomServiceGatewayTest,LiveKitMediaGrantAdapterTest,LiveKitLocalInfrastructureConfigTest,CoturnInfrastructureConfigTest,ConfiguredLiveKitCredentialSourceTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
.\mvnw -pl battle '-Dtest=LiveKitRoomReconcilerTest,IssueMediaGrantUseCaseImplTest,MediaLifecycleServiceTest,MediaLifecycleIntegrationTest,MediaGrantSecurityPolicyTest' test
.\mvnw -pl battle '-Dtest=ConnectBattleParticipantUseCaseTest,LiveKitWebhookServiceTest,LiveKitLocalInfrastructureConfigTest' test
.\mvnw -pl battle '-Dtest=E2eeKeyEnvelopeServiceTest,E2eeKeyEnvelopeTest,MediaGrantAuthorisationTest,MediaGrantReadyEventSchemaTest,MediaPrivacyTest,MediaGrantClaimsTest' test
.\mvnw -pl battle '-Dtest=LiveKitRoomServiceNetworkIntegrationTest' test
.\mvnw -pl application -am -Pdatabase-integration '-Dtest=MinduelApplicationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Compose rendering is checked with:

```powershell
docker compose --env-file infrastructure/compose/.env.local.example -f infrastructure/compose/compose.yaml --profile emulator -f infrastructure/compose/compose.emulator.yaml config --quiet
```

With the matching topology running and an authorized Android target attached:

```powershell
python scripts/verify_media_paths.py --profile emulator
python scripts/verify_media_paths.py --profile lan --lan-ip <development-machine-private-ip>
```

These commands must produce two passing evidence files before item 195 is checked. A host-side UDP datagram verifies the advertised mapping, while the final two-device battle remains the authoritative proof that ICE selected a working direct UDP, TCP-fallback, or TURN candidate and that two-way encrypted audio flowed.
