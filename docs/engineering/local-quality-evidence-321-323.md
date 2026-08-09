# Local quality evidence (items 321–323)

These gates produce evidence for full local operation only. They use synthetic/local data and do
not establish commercial-production security, accessibility certification, or capacity.

## 321 — accessibility, localisation, and adverse states

With at least one authorized Android device connected, run:

```powershell
python .\scripts\run_accessibility_e2e.py
```

The command builds and installs the debuggable `localReview` app and its instrumentation APK. It
records a device screenshot and unmerged Compose semantics tree for English, Arabic RTL, TalkBack
semantics, 200% text, required contrast, reduced motion, offline, and dependency-error states. It
also records every required colour-pair ratio. Evidence is written to
`build/evidence/accessibility/<UTC timestamp>/`. When several devices are attached, pass
`--serial <adb-serial>` to choose one; otherwise the first stable serial is used.

## 322 — local security negative suite

Start the healthy local stack, then run:

```powershell
python .\scripts\run_local_security_negative.py
```

The live portion attacks the deployed HTTPS and WSS boundaries for account enumeration,
BOLA/IDOR, command forgery, oversized input, injection strings, command bursts, and oversized
frames. Focused Java suites then prove the complete participant authorization matrix, stale
sequence rejection, duplicate-score idempotency, simultaneous reveal, live strike concealment,
and hostile catalogue input behavior. Any required sub-suite failure makes the manifest fail.

## 323 — modest workstation capacity discovery

Start the healthy local stack, then explicitly authorize bounded synthetic load:

```powershell
python .\scripts\run_local_capacity.py --confirm "RUN MINDUEL LOCAL LOAD"
```

The reviewed bounds and stop thresholds are in `config/local-capacity.yaml`. The runner staircases
REST and WebSocket concurrency, exercises PostgreSQL with `pgbench`, Redis with
`redis-benchmark`, runs exact and ANN-plus-rerank matching microbenchmarks at 100 and 1,000
candidates, and executes the real containerized encrypted LiveKit direct/TURN media suite plus
media admission-limit tests. The report states only the largest passing measured REST/WebSocket
step and an explicitly labelled media lower bound. Re-run after workstation, Docker resource, or
network-topology changes.

The destructive clean-volume `scripts/local_acceptance.py` orchestration invokes all three gates
and nests their manifests under the parent acceptance evidence directory.
