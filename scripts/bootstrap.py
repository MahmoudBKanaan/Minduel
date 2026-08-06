#!/usr/bin/env python3
"""Fail-closed, dependency-free preflight for the supported local toolchain."""
from __future__ import annotations

import json
import os
import platform
import re
import subprocess
import sys
from dataclasses import dataclass
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "config" / "local-toolchain.yaml"


@dataclass(frozen=True)
class Result:
    name: str
    expected: str
    actual: str | None
    guidance: str

    @property
    def passed(self) -> bool:
        return self.actual == self.expected


def manifest_version(key: str, *, nested: str | None = None) -> str:
    """Read one quoted version from the controlled YAML without requiring PyYAML."""
    text = MANIFEST.read_text(encoding="utf-8")
    if nested:
        block = re.search(
            rf"(?ms)^  {re.escape(key)}:\s*$.*?(?=^  [A-Za-z]|^policy:)", text
        )
        if not block:
            raise RuntimeError(f"missing toolchain block: {key}")
        if "." in nested:
            section, field = nested.split(".", 1)
            match = re.search(
                rf'(?ms)^    {re.escape(section)}:\s*$.*?^      {re.escape(field)}: "([^"]+)"$',
                block.group(),
            )
        else:
            match = re.search(rf'(?m)^    {re.escape(nested)}: "([^"]+)"$', block.group())
    else:
        match = re.search(
            rf'(?ms)^  {re.escape(key)}:\s*$.*?^    version: "([^"]+)"$', text
        )
    if not match:
        raise RuntimeError(f"missing toolchain version: {key}.{nested or 'version'}")
    return match.group(1)


def run(command: list[str], *, cwd: Path = ROOT) -> tuple[int, str]:
    try:
        completed = subprocess.run(
            command,
            cwd=cwd,
            capture_output=True,
            text=True,
            timeout=45,
            check=False,
        )
    except FileNotFoundError:
        return 127, "command not found"
    except subprocess.TimeoutExpired:
        return 124, "version check timed out after 45 seconds"
    output = "\n".join(part.strip() for part in (completed.stdout, completed.stderr) if part.strip())
    return completed.returncode, output


def command_result(
    name: str,
    expected: str,
    command: list[str],
    pattern: str,
    guidance: str,
    *,
    cwd: Path = ROOT,
) -> Result:
    code, output = run(command, cwd=cwd)
    match = re.search(pattern, output, re.IGNORECASE | re.MULTILINE) if code == 0 else None
    actual = match.group(1).lstrip("v") if match else None
    if code != 0 and output:
        actual = f"unavailable ({output.splitlines()[-1][:160]})"
    return Result(name, expected, actual, guidance)


def source_property(directory: Path, key: str = "Pkg.Revision") -> str | None:
    path = directory / "source.properties"
    if not path.is_file():
        return None
    match = re.search(rf"(?m)^{re.escape(key)}\s*=\s*(.+?)\s*$", path.read_text(encoding="utf-8"))
    return match.group(1) if match else None


def android_sdk_results() -> list[Result]:
    root_value = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    guidance = (
        "Install the pinned Android SDK packages from Android Studio SDK Manager, then set "
        "ANDROID_SDK_ROOT (do not commit android/local.properties)."
    )
    if not root_value:
        return [Result("Android SDK root", "configured", None, guidance)]
    sdk = Path(root_value).expanduser()
    if not sdk.is_dir():
        return [Result("Android SDK root", "configured", str(sdk), guidance)]

    expected_platform = manifest_version("androidSdk", nested="platform")
    expected_build_tools = manifest_version("androidSdk", nested="buildTools")
    expected_platform_tools = manifest_version("androidSdk", nested="platformTools")
    expected_emulator = manifest_version("androidSdk", nested="emulator")
    expected_image = manifest_version("androidSdk", nested="twoDeviceSystemImage")
    platform_api = re.search(r"(\d+)", expected_platform)
    platform_directory = sdk / "platforms" / f"android-{platform_api.group(1) if platform_api else expected_platform}"
    image_directory = sdk.joinpath(*expected_image.split(";"))
    return [
        Result("Android SDK platform", expected_platform, expected_platform if (platform_directory / "android.jar").is_file() else None, guidance),
        Result("Android build-tools", expected_build_tools, source_property(sdk / "build-tools" / expected_build_tools), guidance),
        Result("Android platform-tools", expected_platform_tools, source_property(sdk / "platform-tools"), guidance),
        Result("Android emulator", expected_emulator, source_property(sdk / "emulator"), guidance),
        Result("Android two-device image", expected_image, expected_image if image_directory.is_dir() else None, guidance),
    ]


def android_studio_result() -> Result:
    expected = manifest_version("androidStudio")
    candidates: list[Path] = []
    if os.environ.get("ANDROID_STUDIO_HOME"):
        candidates.append(Path(os.environ["ANDROID_STUDIO_HOME"]))
    if sys.platform == "win32":
        candidates.append(Path(os.environ.get("ProgramFiles", "C:/Program Files")) / "Android" / "Android Studio")
    elif sys.platform == "darwin":
        candidates.append(Path("/Applications/Android Studio.app/Contents"))
    else:
        candidates.extend((Path("/opt/android-studio"), Path.home() / "android-studio"))
    for candidate in candidates:
        info = candidate / "product-info.json"
        if info.is_file():
            actual = str(json.loads(info.read_text(encoding="utf-8")).get("version", "")) or None
            return Result("Android Studio", expected, actual, "Install the exact stable Android Studio version documented in docs/engineering/local-toolchain.md.")
    return Result("Android Studio", expected, None, "Install the exact stable Android Studio version or set ANDROID_STUDIO_HOME to its installation directory.")


def checks() -> list[Result]:
    windows = sys.platform == "win32"
    maven = [str(ROOT / "backend" / ("mvnw.cmd" if windows else "mvnw")), "--version"]
    gradle = [str(ROOT / "android" / ("gradlew.bat" if windows else "gradlew")), "--version", "--no-daemon"]
    results = [
        command_result("JDK", manifest_version("jdk"), ["java", "--version"], r"\b(\d+\.\d+\.\d+\+\d+(?:-LTS)?)\b", "Install Eclipse Temurin 25.0.3+9-LTS and set JAVA_HOME/PATH to it."),
        command_result("Maven distribution", manifest_version("mavenWrapper", nested="distributionVersion"), maven, r"Apache Maven\s+([^\s]+)", "Restore/use backend/mvnw; no system Maven installation is required.", cwd=ROOT / "backend"),
        command_result("Gradle wrapper", manifest_version("gradleWrapper"), gradle, r"^Gradle\s+([^\s]+)", "Restore/use android/gradlew with the checked-in wrapper properties.", cwd=ROOT / "android"),
        command_result("Node.js", manifest_version("node"), ["node", "--version"], r"v([^\s]+)", "Install Node.js 24.18.0 using .nvmrc or .tool-versions."),
        command_result("pnpm", manifest_version("pnpm"), ["pnpm", "--version"], r"^([^\s]+)$", "Enable Corepack and activate pnpm 11.4.0 (`corepack prepare pnpm@11.4.0 --activate`)."),
        Result("Python", manifest_version("python"), platform.python_version(), "Install Python 3.13.14, then run `python scripts/bootstrap_python.py`."),
        command_result("Terraform", manifest_version("terraform"), ["terraform", "version"], r"Terraform\s+v([^\s]+)", "Install Terraform 1.15.5 and add it to PATH."),
        command_result("Docker Engine", manifest_version("dockerEngine"), ["docker", "version", "--format", "{{.Server.Version}}"], r"^([^\s]+)$", "Install/start Docker Desktop or Docker Engine 29.6.2; confirm `docker version` reaches the daemon."),
        command_result("Docker Compose", manifest_version("dockerCompose"), ["docker", "compose", "version", "--short"], r"^v?([^\s]+)$", "Install the Docker Compose 5.1.4 plugin."),
        command_result("adb", manifest_version("androidSdk", nested="adb"), ["adb", "version"], r"Version\s+([^\s]+)", "Install Android SDK Platform-Tools 36.0.0 and add platform-tools to PATH."),
        android_studio_result(),
    ]
    openssl = command_result("OpenSSL", manifest_version("localTls", nested="preferred.version"), ["openssl", "version"], r"OpenSSL\s+([^\s]+)", "Install OpenSSL 3.5.7 LTS or the permitted mkcert 1.4.4 alternative.")
    if not openssl.passed:
        mkcert = command_result("mkcert", manifest_version("localTls", nested="permittedAlternative.version"), ["mkcert", "-version"], r"v?([^\s]+)", openssl.guidance)
        results.append(mkcert if mkcert.passed else openssl)
    else:
        results.append(openssl)
    results.extend(android_sdk_results())
    return results


def main() -> int:
    if not MANIFEST.is_file():
        print(f"ERROR: toolchain manifest is missing: {MANIFEST}", file=sys.stderr)
        return 2
    try:
        results = checks()
    except (OSError, RuntimeError, ValueError, json.JSONDecodeError) as error:
        print(f"ERROR: cannot evaluate toolchain manifest: {error}", file=sys.stderr)
        return 2

    print(f"Minduel local toolchain preflight ({platform.system()} {platform.machine()})")
    for result in results:
        marker = "PASS" if result.passed else "FAIL"
        actual = result.actual or "missing"
        print(f"[{marker}] {result.name}: expected {result.expected}; found {actual}")
        if not result.passed:
            print(f"       Fix: {result.guidance}")
    failures = [result for result in results if not result.passed]
    print(f"\n{len(results) - len(failures)}/{len(results)} checks passed.")
    if failures:
        print("Bootstrap blocked: resolve every FAIL above and rerun this command.", file=sys.stderr)
        return 1
    print("Bootstrap passed. Create the isolated Python environment with scripts/bootstrap_python.py.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
