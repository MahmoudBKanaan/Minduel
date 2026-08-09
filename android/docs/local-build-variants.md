# Local Android build variants

The app module is checked-in source under `android/app`; no build or launch command extracts or
reads `app.zip`.

## Emulator debug

The ordinary debug build uses Android emulator host forwarding:

- REST: `http://10.0.2.2:9000/`
- WebSocket: `ws://10.0.2.2:9000/ws`
- LiveKit: `ws://10.0.2.2:7880`
- TURN discovery: `turn:10.0.2.2:3478`

Cleartext is allow-listed only for emulator/loopback hosts. Network logging is enabled and must
never log authorization, session, TURN credential, or E2EE key material.

## TLS local review

Run `./gradlew assembleLocalReviewDebug`. This stable root task assembles the
`productionStandardLayoutLocalReview` variant with debug signing. It uses
`api.minduel.local`, `livekit.minduel.local`, and `turn.minduel.local`, forbids cleartext, and
trusts the deliberately installed local development CA through the local-review-only network
security configuration.

## Physical device / LAN

Run `./gradlew assembleLocalLanReviewDebug`. The physical-device variant is separately identified
as `.lan`, uses debug signing, forbids cleartext, and accepts endpoint overrides without embedding
credentials:

```text
-PMINDUEL_LAN_API_BASE_URL=https://api.minduel.local/
-PMINDUEL_LAN_WEBSOCKET_URL=wss://api.minduel.local/ws
-PMINDUEL_LAN_LIVEKIT_SIGNAL_URL=wss://livekit.minduel.local
-PMINDUEL_LAN_TURN_ICE_URLS=turn:turn.minduel.local:3478,turns:turn.minduel.local:5349
```

The phone must resolve these names to the development machine's LAN address and trust the local
CA. TURN usernames/passwords, LiveKit grants, participant tokens, and E2EE material are supplied
at runtime by the authenticated backend and are never Gradle properties or BuildConfig fields.
