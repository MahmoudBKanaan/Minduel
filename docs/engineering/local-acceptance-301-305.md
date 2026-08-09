# Local acceptance orchestration (items 301–310)

Run from the repository root in PowerShell. This command deliberately deletes only the named
`minduel-local` Compose volumes, rebuilds the stack, applies migrations and deterministic synthetic
seeds, waits for all health checks, starts network test clients, and collects evidence even on failure:

```powershell
python .\scripts\local_acceptance.py --confirm "RESET MINDUEL LOCAL"
```

The stack remains running after the command so a failed acceptance run can be diagnosed. Add
`--stop-after` when an ephemeral run is preferred. Evidence is written under
`build/evidence/local-acceptance/<UTC timestamp>/`; `manifest.json` is the authoritative pass/fail
summary and `compose-logs.txt` is always collected.

The live REST suite loads both versioned OpenAPI documents and sends an actual request to every
participant and administration operation through the TLS reverse proxy. It authenticates as the
ordinary seeded participant and as the minimum permitted seeded administrator role, performs step-up
where declared, and rejects undocumented status codes or any server error.

The WebSocket acceptance uses raw RFC 6455 clients against `wss://api.minduel.local/ws/battles` to
prove handshake authorization, version negotiation, commands, ACK duplicate suppression, reconnect
cursor parsing, command-rate enforcement, and frame limits. The complete dependency-backed Spring
network test supplies a durable battle and proves recipient events, sequence, ACK, replay, snapshot
recovery, disconnect/reconnect, and private projection. This is not a direct gateway-method test.

The media step starts the pinned real LiveKit and Coturn containers plus two synthetic clients. Both
clients publish encrypted mono Opus and decrypt peer audio; the second scenario forbids direct ICE
candidates and therefore proves TURN relay. Revocation, reauthorization/reconnect, and room deletion
are also mandatory. LiveKit Cloud is never used.

The final Android step builds the debuggable `localReview` APK, requires exactly two authorized ADB
targets, installs the same APK on both, verifies the installed package has the `DEBUGGABLE` flag,
and runs Maestro locally against explicit device serials. It performs two independent first-run
magic-link registrations through Mailpit, 100 assessment responses per client, exact-competition
matching, a complete ten-round battle, and random matching with four-option negotiation. There is no
plan/dry-run success path. Device screenshots, Maestro output and a redacted manifest are stored under
the acceptance evidence directory. Run only the Android portion with:

```powershell
python .\scripts\run_android_e2e.py --build `
  --scenario first-run-en `
  --scenario competition-match `
  --scenario ten-round-all-fair `
  --scenario random-match
```

Maestro CLI and `adb` must be on `PATH`; two targets must report state `device`. The emulator Compose
profile exposes Mailpit only on `127.0.0.1:8025`. Ports 8080 and 8081 are not used.

This command proves local behavior only. It does not change or waive commercial release gates.
