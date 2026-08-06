# Baseline Profile generation (ticket 2251)

Critical routes: **startup**, **home**, **assessment**, **competition discovery**, **battle**.

```bash
./gradlew :baselineprofile:generateBaselineProfile
# or connected collection depending on AGP / plugin version
./gradlew :app:generateProductionReleaseBaselineProfile
```

Wire the generated profile into `:app` via `baselineProfile(project(":baselineprofile"))`
and ProfileInstaller (release builds). Evidence under `build/evidence/performance/android/baseline-profile/`.
