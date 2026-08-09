# Local LiveKit or TURN failure

## Detect and diagnose

Run `python scripts/local_stack.py status --strict`; compare `liveKitRooms` with `activeBattles`.
Inspect `docker logs --since 15m minduel-local-livekit-1` and
`docker logs --since 15m minduel-local-coturn-1`. Use the Media dashboard and the
`MinduelLiveKitJoinFailure`, `MinduelTurnFailure`, and `MinduelRoomLeak` alerts. Verify ports 7880,
7881, 7882/UDP, 3478/UDP+TCP, and 5349/TCP are reachable for the selected profile.

## Recover

Run `docker restart minduel-local-livekit-1 minduel-local-coturn-1`, then reconnect clients so the
backend can reissue grants only for eligible active battles. Do not create rooms or grants manually
and never switch to LiveKit Cloud.

## Verify

Run `python scripts/local_stack.py status --strict`. Join with two local clients, verify direct UDP,
then TURN relay fallback, mute/unmute, reconnect, participant revocation, and room cleanup.
