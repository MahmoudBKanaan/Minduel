# Android Macrobenchmark (ticket 2250)

KB §30.5 / §30.2 — cold/warm start, semantic canvas, assessment scrolling, battle recomposition.

```bash
# From minduel/android after settings include
./gradlew :macrobenchmark:connectedBenchmarkAndroidTest
```

Evidence: `build/evidence/performance/android/macrobenchmark/`.
