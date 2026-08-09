# Local acceptance scenarios 311–315

The machine-readable authority is `config/extended-e2e-scenarios.yaml`; the only executor is
`scripts/run_extended_e2e.py`. Every run writes a manifest with `dryRun: false` and fails closed if
a required Maven test marker, Docker dependency, Maestro flow, or device is missing.

Run deterministic battle boundaries and real container media:

```powershell
python .\scripts\run_extended_e2e.py `
  --scenario three-strike --scenario five-strike --scenario double-disqualification `
  --scenario tie --scenario zero-score --scenario maximum-score `
  --scenario duplicate-command --scenario timeout --scenario progression-cap `
  --scenario audio-e2e
```

After two fully onboarded Android clients have entered the same active battle, run the device and
resilience scenarios:

```powershell
python .\scripts\run_extended_e2e.py `
  --scenario audio-route-change `
  --scenario direct-network-reconnect `
  --scenario backend-restart `
  --serial DEVICE_A --serial DEVICE_B
```

Speaker and earpiece are exercised through the application route control. Wired-headset and
Bluetooth evidence is required only on a representative device that reports that route as connected;
the runner records `dumpsys audio` capability evidence and never reports absent hardware as tested.
The direct-network test disables Wi-Fi and mobile data only on client A, restores both in a `finally`
path, and requires recovery in under 60 seconds. The restart test restarts only the Compose backend,
waits for its health check, and accepts either a restored authoritative battle or the documented safe
termination surface. Ports 8080 and 8081 are not used.
