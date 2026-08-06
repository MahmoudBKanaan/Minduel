# Android screens 19–28: backend capability gaps

This record covers the ten Android reference screens added in August 2026. The app renders unavailable or empty states for data the current server contracts cannot supply. Production builds must not substitute sample participants, ranks, scores, achievements, sanctions, or dates.

## Available and integrated

- Profile identity, visibility, and matching-use settings: `GET /v1/profile`, `PATCH /v1/profile`.
- Battle history and cursor pagination: `GET /v1/history`.
- Server-authoritative aggregate battle result: `BATTLE_RESULT_READY`.
- Queue membership and cancellation: the existing random/competition queue APIs.
- Reports, optional immediate block, and appeals: `POST /v1/reports`, `POST /v1/blocks`, `POST /v1/appeals`.
- Export and deletion workflows: the existing data export and account deletion APIs, including recent-authentication and idempotency headers.
- Analytics consent, when an active `ANALYTICS` policy exists; otherwise the control reports that the capability is unavailable.

## Missing server capabilities

### Friends and direct challenges (screens 25–26)

There is no contract for friends, invitations, presence/availability, a friend's public profile, removing a friend, shared battles, or direct challenges. The current UI therefore shows a production empty/unavailable state and disables mutations.

Suggested contract surface:

- `GET /v1/friends?status=&cursor=&limit=`
- `GET /v1/friend-invitations?cursor=&limit=`
- `GET /v1/participants/{participantId}/public-profile`
- `POST /v1/friend-invitations`, `POST /v1/friend-invitations/{id}/accept`, `DELETE /v1/friends/{participantId}`
- `POST /v1/direct-challenges` with competition version, language, boundaries, idempotency key, and expiry
- Presence and challenge lifecycle WebSocket events carrying monotonically increasing sequence numbers

Authorization must expose only participant-selected public fields. Protected traits, private assessment values, email, raw moderation data, and private scores must never be returned.

### Profile statistics and progression (screen 21)

`GET /v1/profile` does not supply wins, debate count, streak, fair-play percentage, level/XP, title progression, public achievements, or cooldown timestamps. Those sections intentionally render as unavailable instead of presenting the reference image's sample values.

Add a server-derived profile summary resource if these values are product requirements. Scoring, fair-play, and progression values must remain server-authoritative.

### Detailed result and rematch (screen 19)

`BATTLE_RESULT_READY` contains aggregate scores, outcome, experience, and title, but no per-round score breakdown. Add per-round values to the immutable result event or expose `GET /v1/battles/{battleId}/result` with visibility rules.

There is also no rematch resource tying the same two participants to a new consented match. The current Rematch action joins a new random queue. A dedicated rematch flow would need an expiring invitation, both participants' acceptance, current boundary/consent checks, and idempotency.

### Moderation action summary and appeal evidence (screen 28)

Appeal submission exists, but there is no participant-facing resource that returns the moderation action, decision date, category, sanction, appeal eligibility, or deadline. The appeal screen can only be actionable when launched with a server-issued moderation action identifier and summary; otherwise it is read-only.

The appeal API accepts a statement only. Image evidence upload is not implemented. A future evidence contract should use pre-signed uploads, malware/content scanning, strict MIME and count limits, retention rules, and references in the appeal request. Audio must remain prohibited and must never be recorded or uploaded.

### Settings destinations (screen 22)

The ten-screen scope includes the settings index and privacy/data detail, but not dedicated notification, accessibility, audio, session-security, support, or account-detail resources/screens. Unsupported rows report an unavailable state instead of silently doing nothing. Language and privacy routes are integrated.

### Android realtime delivery

The Android `core-realtime` module currently defines validated event/command models and reducers, but the repository has no production WebSocket connection, authentication/refresh, resume cursor, event dispatcher, or lifecycle integration that invokes `onMatchFound`, battle round callbacks, and `onBattleResultReady` at runtime. REST recovery can restore a battle snapshot, but cannot replace live event delivery.

Before release, add a lifecycle-aware realtime client that:

- authenticates without logging credentials;
- resumes from the last accepted sequence and rejects stale/duplicate events;
- dispatches validated events to the app state holder;
- reconnects with bounded backoff and snapshot reconciliation;
- records operational telemetry without audio, message content, or prohibited personal data.

## Release implication

Screens 19–24 and 27 use existing contracts where available and expose honest unavailable states for absent fields. Screens 25–26 are UI-complete but not feature-complete until the friends/direct-challenge contracts exist. Live matchmaking and battle-result transitions also require the Android realtime client above. These gaps remain release blockers for claiming end-to-end production completeness.
