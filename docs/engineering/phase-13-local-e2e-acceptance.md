# Phase 13 — complete local E2E and endurance acceptance

Phase 13 is the final full-local-operation gate. It does not claim commercial-production
readiness and does not waive the separate release gates in the controlled knowledge base.

## One command

Connect and authorize the two acceptance devices, then run from a clean immutable commit:

```powershell
python .\scripts\phase13_acceptance.py `
  --confirm "RESET AND RUN MINDUEL PHASE 13" `
  --duration-hours 4
```

After the initial confirmation argument, the command has no interactive prompt or manual database
step. It resets and starts the complete stack, runs every required participant, administrator,
security, accessibility, resilience, media, and two-device workflow, and then runs the multi-hour
soak. Any earlier failure prevents the soak from being represented as executed.

Evidence is written beneath `build/evidence/phase-13/<UTC timestamp>/`. The authoritative exit
result is `phase13-exit.json`; neither an individual test nor a partial soak can mark Phase 13 as
passed.

## Soak behavior

`config/local-soak.yaml` defines the four-hour default and the two-hour absolute acceptance
minimum. Every minute the runner performs authenticated REST traffic, WebSocket connect/ACK/close
churn, and periodic two-participant queue join/cancel churn. It records:

- memory for every Compose container and median first/last-window growth;
- Redis presence TTLs and WebSocket session cleanup;
- PostgreSQL reservations that remain active after expiry;
- bounded recipient replay-buffer length and total event-buffer growth;
- LiveKit room count against the starting baseline;
- container health and request error rate.

`--smoke` creates two short samples for runner development, always records
`acceptanceEligible: false`, and therefore can never satisfy Phase 13.

## Failure evidence and privacy

Every authoritative E2E runner invokes `scripts/e2e_failure_evidence.py` after failure. The bundle
contains redacted container logs, OTel trace excerpts, Compose status/stats, bounded database state
references, device logcat, a terminal screenshot, and—where a device was involved—a five-second
silent terminal-state screen recording. Playwright retains screenshot, video, and trace only on
failure. The evidence scan rejects `.wav`, `.mp3`, `.ogg`, `.opus`, `.pcm`, and other audio
artifacts. Audio content is never recorded or copied.

## Exit conditions

`scripts/phase13_exit.py` fails unless:

1. every configured complete-local acceptance step exists and passed;
2. the soak passed and ran for at least two hours;
3. authoritative runners contain no dry-run, pending-artifact, pending-query, or interactive-input
   path;
4. every recorded failure has a complete evidence manifest;
5. no audio evidence exists; and
6. evidence is generated from a clean Git commit.

The current repository must not be described as Phase 13 complete until this command produces a
PASS manifest. In particular, the previously observed forced-TURN relay timeout and the absence of
two connected devices remain real blockers to generating passing evidence.
