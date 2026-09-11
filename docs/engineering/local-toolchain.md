# Supported Local Toolchain

The normative, machine-readable local toolchain is [`config/local-toolchain.yaml`](../../config/local-toolchain.yaml). The versions below are the single supported baseline for reproducible local work. A different patch or major version is not supported until the manifest, compatibility tests, checksums, and this document are changed in one reviewed pull request.

## Exact versions

| Tool | Supported local version | Repository control |
|---|---:|---|
| Java/JDK | Eclipse Temurin `25.0.3+9-LTS` | `.java-version`, `.tool-versions`, Java 25 toolchains |
| Maven Wrapper | `3.3.4` | `backend/mvnw*`, `backend/.mvn/wrapper/` |
| Maven distribution | `3.9.16` | Wrapper URL and SHA-256; system Maven is not required |
| Android Studio | Quail 2 stable, `2026.1.2` | Supports AGP 7.1 through 9.3 |
| Android SDK Platform | `platforms;android-37.0` | `compileSdk = 37` |
| Android SDK Build Tools | `36.0.0` | AGP 9.3 default/compatible build tools |
| Android SDK Platform-Tools / adb | `36.0.0`, adb build `36.0.0-13206524` | Two-device and emulator command-line control |
| Android Emulator / two-device image | Emulator `37.1.11`; `system-images;android-36;google_apis_playstore;x86_64` | Two separate AVDs are required for participant E2E testing |
| Android target/minimum SDK | target `36`; minimum `28` | Application convention plugin |
| Kotlin | `2.4.10` | Android version catalogue and root plugin declaration |
| Android Gradle Plugin | `9.3.0` | Version catalogue and root plugin declaration |
| Gradle Wrapper | `9.5.1` | Wrapper URL, distribution checksum, and wrapper-JAR checksum |
| Node.js | `24.18.0` | `.nvmrc`, `.tool-versions`, and `admin-web/package.json` |
| pnpm | `11.4.0` | `.tool-versions`, Corepack, and `packageManager` |
| Python | `3.13.14` | Local repository tooling; standard GIL build |
| Terraform | `1.15.5` | `.tool-versions` and infrastructure validation/planning |
| Docker Engine | `29.6.2` | Local Compose host runtime |
| Docker Compose plugin | `5.1.4` | Invoke as `docker compose`, never legacy `docker-compose` |
| Local TLS | OpenSSL `3.5.7` LTS | Used by `scripts/create-local-tls.py` |
| Local TLS alternative | mkcert `1.4.4` | Permitted instead of OpenSSL when its local CA is explicitly trusted |

The Android combination is deliberate: Android Studio Quail 2 supports AGP 9.3; AGP 9.3 requires Gradle 9.5.0 or newer and supports API 37; Gradle 9.5.1 supports running on Java 25. Build Tools 36.0.0 is the AGP 9.3 default. Target SDK remains 36 until its separate behavior and store-policy gate is approved.

## Required verification

Run these commands from the repository root after installation:

```text
java --version
backend/mvnw --version
android/gradlew --version
node --version
corepack pnpm --version
python --version
terraform version
docker version
docker compose version
openssl version
adb version
```

`backend/mvnw --version` and `android/gradlew --version` must work with `mvn` and `gradle` absent from `PATH`. The wrappers validate pinned distributions by SHA-256. `adb devices -l` must list each required emulator or physical device separately before two-participant testing.

Android SDK packages may be installed through Quail 2's SDK Manager. Do not commit `android/local.properties`; use `ANDROID_HOME`/`ANDROID_SDK_ROOT` or IDE-local configuration.

## Controlled upgrade sources

- Android Studio/AGP compatibility: <https://developer.android.com/build/releases/about-agp>
- AGP 9.3 compatibility: <https://developer.android.com/build/releases/agp-9-3-0-release-notes>
- Gradle Java compatibility: <https://docs.gradle.org/9.5.1/userguide/compatibility.html>
- Maven Wrapper: <https://maven.apache.org/wrapper/>
- Android Platform-Tools: <https://developer.android.com/tools/releases/platform-tools>
- Docker Engine: <https://docs.docker.com/engine/release-notes/29/>
- Docker Compose: <https://github.com/docker/compose/releases>
- OpenSSL releases: <https://openssl-library.org/source/>

Dependency-verification metadata has a separate review procedure in [`android-dependency-verification.md`](android-dependency-verification.md).
