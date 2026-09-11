# Local Redis loss

## Detect and diagnose

Run `python scripts/local_stack.py status --strict`. Inspect
`docker logs --since 15m minduel-local-redis-1` and the Matchmaking dashboard. The
`MinduelRedisFailure` alert fires when Redis receiver telemetry disappears. PostgreSQL remains the
authority for durable battles; Redis contains approved ephemeral coordination only.

## Recover

1. Run `docker restart minduel-local-redis-1`.
2. If Redis cannot start, run `python scripts/local_stack.py stop` followed by
   `python scripts/local_stack.py start`.
3. Do not reconstruct queue, presence, reservation, or WebSocket keys manually. Let TTLs,
   authenticated heartbeats, reconnect snapshots, and queue re-entry rebuild ephemeral state.

## Verify

Run `python scripts/local_stack.py status --strict`, reconnect both clients, and confirm queue join,
cancel, WebSocket heartbeat, and battle snapshot recovery.
