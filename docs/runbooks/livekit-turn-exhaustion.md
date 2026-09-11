# LiveKit and TURN exhaustion response

Owner: Media On-call and Cloud On-call  
Tickets: 2163  
KB: §18, §24, §29

## Trigger and safety

Trigger on room/allocation caps, media-join regression, relay bandwidth saturation, credential abuse
or regional SFU/TURN exhaustion. Provider-approved exercises only; never record audio.

## Containment

1. Declare incident and capture room, participant, allocation, bandwidth and join-failure metrics.
2. Verify authenticated five-minute grants/credentials, two-person rooms and microphone-only grants.
3. Enforce TURN IP/account/global allocation and bandwidth quotas.
4. Activate `MEDIA_GRANTS` or limit new rooms while preserving existing rooms.
5. If integrity cannot be maintained, pause new battles; do not terminate active rooms without the
   incident commander’s documented decision.

## Validation and recovery

Verify existing room continuity, participant count, expired allocation cleanup, battle-state
consistency and new-room/allocation recovery. Restore capacity region by region and observe joins.

## Evidence

Preserve provider cases/approval, capacity and bandwidth graphs, credential/allocation statistics,
media-join results, integrity checks, cost and recovery timestamps.
