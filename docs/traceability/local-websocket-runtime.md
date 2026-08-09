# Local participant WebSocket protocol and traceability

This is the authoritative local control-plane contract for readiness items 164–179. Live audio never uses this connection; it remains on LiveKit/WebRTC.

## Connection contract

| Concern | Authoritative behavior |
|---|---|
| Endpoint | `wss://api.minduel.local/ws/battles` through the local edge, or `/ws/battles` on the backend during an isolated direct test. |
| Authentication | The HTTP upgrade must carry `Authorization: Bearer <access-token>`. The token, durable session, account binding, and account status are revalidated. A client cannot supply or replace an account/participant identifier after upgrade. |
| Protocol/version | The client must offer WebSocket subprotocol `minduel.v1`, send `X-Minduel-Client-Version`, and use JSON `schemaVersion: "1.0"`. Unsupported clients receive HTTP 426; unauthenticated clients receive HTTP 401. |
| Session rule | Exactly one live socket is allowed for an authenticated application session and one socket per account in a backend instance. Redis owns the cross-instance session lease; accepted traffic renews it and close removes it. |
| Frames | Text JSON only. Binary frames are rejected. A frame is at most 16 KiB at the strict parser boundary, unknown fields/types are rejected, and client-supplied identity fields are never used for authorization. |
| Heartbeat | Send `HEARTBEAT` every 15 seconds. The gateway has a 90-second idle limit and renews the Redis session lease when a valid command is processed. |
| Sequence/ACK | Battle commands carry `expectedSequence` and a unique `clientCommandId`. Server battle events carry a monotonically increasing `sequence`; the client sends `ACK` with its highest contiguous processed sequence. More than 128 unacknowledged sequenced events closes a slow consumer. |
| Reconnect | Reconnect with the same bearer token, client-version header, and subprotocol after the old connection is closed or its lease expires. Supply `battleId=<uuid>&afterSequence=<last-contiguous-sequence>` together. The server replays a contiguous compatible recipient stream; if it cannot, it sends a participant-safe `STATE_SNAPSHOT` over the socket before accepting further state-changing commands. |
| Replay window | Redis retains at most 256 recipient-specific events per battle/account key and refreshes a 30-minute TTL on append. ACK state is advanced atomically and retained for 24 hours. |
| Revocation/cleanup | Valid traffic renews both the socket lease and the 45-second presence key. Compare-and-delete Lua cleanup cannot remove a replacement connection. Session/account revocation messages close matching sockets immediately. |
| Resource limits | One socket per account/session lease, 16 KiB text frames, command-rate and idle limits in the gateway, 128 outstanding deliveries, per-battle duplicate suppression, and slow-consumer closure are enforced before domain mutation. |

## Command routing

The network handler passes every inbound text frame to the existing strict `WebSocketGateway` and `WebSocketCommandObjectMapper`. `MATCH_ACCEPT` routes to `RespondToMatchUseCase`; discussion, readiness, and leave commands route to their dedicated use cases; battle state commands route to `BattleCommandService`; `ACK` advances backpressure state and persists the last acknowledgement. All routes derive the actor from the authenticated socket binding.

## Recipient delivery and privacy

Match events and battle outbox events publish only to `participant-events:{accountId}`. The handler resolves that channel to the socket that was bound during the authenticated upgrade. Battle events are materialized separately for each participant, tagged with that recipient, and stored under a recipient-specific replay key. The outbound source is the deliberately minimized outbox payload; it contains event identity and sequence, not concealed scores, fairness responses, strike totals, or opponent-private state. A richer event must introduce an explicit reviewed recipient projector instead of adding private aggregate data to the shared outbox payload.

| Item | Implementation evidence |
|---|---|
| 164 | This document and the configured `/ws/battles` path define authentication, `minduel.v1`, schema `1.0`, heartbeat, sequence/ACK, and reconnect recovery. |
| 165 | `ParticipantWebSocketConfig` registers a real Spring raw-WebSocket network handler. |
| 166 | `AccessTokenAuthenticationFilter`, `CorrelationHandshakeInterceptor`, and the gateway verifier check token, durable session, account status, client version, schema, and the one-session Redis lease. |
| 167 | The handler and gateway bind immutable account/session IDs from verified token claims; commands receive only that server-created actor context. |
| 168 | Text and binary frames flow from `ParticipantEventWebSocketHandler` into `WebSocketGateway`, its strict parser, limits, and protocol-violation handling. |
| 169 | `BattleWebSocketRuntimeConfig` maps every supported command type to concrete match/battle application services. |
| 170 | Match publication and the battle outbox projector fan out events through recipient Redis channels to live sockets and recipient replay buffers. |
| 171 | Recipient channels, replay keys, envelope identifiers, and safe outbox payloads are projected separately; opponent-private values are absent. |
| 172 | `ReplayBufferRepository` uses recipient-specific Redis lists with a 256-event bound and 30-minute expiry. |
| 173 | Redis Lua advances the highest ACK monotonically; duplicate ACKs and stale expected sequences receive stable outcomes, while live delivery suppresses already delivered sequences. |
| 174 | Upgrade recovery parameters drive contiguous Redis replay; gaps, expiry, or schema mismatch produce an in-band participant-safe `STATE_SNAPSHOT`. |
| 175 | The gateway and network handler enforce connection, frame, command-rate, idle, outstanding-delivery, duplicate, backpressure, and slow-consumer limits. |
| 176 | Heartbeats renew distributed presence and leases; close uses compare-and-delete; session/account revocation pub/sub closes sockets immediately. |
| 177 | `MinduelApplicationTest` authenticates two accounts and uses two Tomcat/Jakarta-backed `StandardWebSocketClient` instances against the random-port server. |
| 178 | `NoLiveStrikeDisclosureTest`, `BattleProjectionPrivacyTest`, the recipient-isolation network assertion, and snapshot fallback assertion prohibit concealed score/strike fields in live events and recovery output. |
| 179 | The dependency-backed application test executes two-client ACK/control delivery, recipient isolation, disconnect cleanup, reconnect, replay, and continuation from the next sequence. |

## Verification

From `backend` with JDK 25:

```powershell
.\mvnw -pl battle,application -am '-Dtest=BattleWebSocketTwoClientIntegrationTest,WebSocketDdosControlledAbuseTest,WebSocketCommandObjectMapperTest,CorrelationHandshakeInterceptorTest,ParticipantWebSocketConfigTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
.\mvnw -pl application -am -Pdatabase-integration '-Dtest=MinduelApplicationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
.\mvnw -pl application -am -DskipTests spotless:check
```
