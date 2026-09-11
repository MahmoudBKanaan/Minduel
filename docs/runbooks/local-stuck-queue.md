# Stuck local matchmaking queue

## Detect and diagnose

Use `python scripts/local_stack.py status --strict`, the Matchmaking dashboard, and the
`MinduelQueueDeadlock` alert. Check backend and Redis logs for the same time window. Confirm Redis
is healthy, the matchmaking admission kill switch is not active, content is seeded, and no active
battle or reservation legitimately excludes the participant.

## Recover

1. Have clients cancel and rejoin through the API; never edit Redis keys.
2. If coordination is unhealthy, run `docker restart minduel-local-redis-1` and reconnect clients.
   Losing local queue/presence keys is expected; durable battle state remains in PostgreSQL.
3. If the backend dispatcher is stalled, run `docker restart minduel-local-backend-1`.

## Verify

Run `python scripts/local_stack.py status --strict`; queue two eligible participants, accept the
20-second reservation, and confirm exactly one durable battle is created.
