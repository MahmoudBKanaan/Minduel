# Local API outage

## Detect

Run `python scripts/local_stack.py status --strict`. Confirm `backendReadiness` is not `UP` or the
`backend`/`reverse-proxy` container is unhealthy. The `MinduelBackendDown` alert should fire after
one minute.

## Diagnose

1. Run `docker logs --since 15m minduel-local-backend-1` and
   `docker logs --since 15m minduel-local-reverse-proxy-1`.
2. Check `https://api.minduel.local/actuator/health/readiness` with the local CA trusted.
3. Check PostgreSQL and Redis in the status output before restarting the backend.
4. Use Grafana’s Application Overview, Loki correlation-ID search, and backend traces to isolate
   the failing boundary. Never paste tokens or request bodies into searches.

## Recover and verify

Run `docker restart minduel-local-backend-1 minduel-local-reverse-proxy-1`. If either container is
missing, run `python scripts/local_stack.py start`. Finish with
`python scripts/local_stack.py status --strict` and an authenticated participant smoke request.
