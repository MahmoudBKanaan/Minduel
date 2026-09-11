# Android Macrobenchmark (ticket 2250)

KB §30.5 / §30.2 — cold/warm start, semantic canvas, assessment scrolling, battle recomposition.

The target is the non-debuggable, minified, resource-shrunk and profileable
`productionStandardLayoutBenchmark` application (`com.minduel.benchmark`). The
benchmark-only activity hosts deterministic auth, discovery, history,
assessment and battle states; it is not packaged in debug or release builds.

```bash
# From minduel/android
./gradlew :app:assembleProductionStandardLayoutBenchmark \
  :macrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=Macrobenchmark
```

Regenerate startup and critical-journey profile sources with:

```bash
./gradlew :macrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.enabledRules=BaselineProfile
```

The checked-in `android/app/src/main/baseline-prof.txt` is packaged into every
optimized app build. Update it from the generated profile output after reviewing
the rules, then rebuild the benchmark APK before accepting new measurements.

Run `tools/run_android_performance_gate.ps1` after installing the benchmark APK.
The gate enforces cold start <= 2 s, scroll jank <= 10%, p95 frame <= 33 ms and
auth PSS <= 150 MiB. Evidence is written under
`build/evidence/performance/android/`.

Release evidence requires three physical-device classes:

| Class | Required profile | Gate |
|---|---|---|
| Low | API 28+, 3–4 GB RAM, entry-level GPU | All journeys and PowerShell gate |
| Mid | Moto G41 or equivalent | All journeys and PowerShell gate |
| High | Current flagship-class Android | All journeys and PowerShell gate |

Missing device classes are a release-evidence failure, not a silently skipped
benchmark.

Evidence: `build/evidence/performance/android/macrobenchmark/`.
