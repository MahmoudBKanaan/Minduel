#!/usr/bin/env python3
"""Test the current candidate through an ephemeral commit and a genuinely clean clone."""
from __future__ import annotations

import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile


ROOT = Path(__file__).resolve().parents[1]
CONFIRMATION = "TEST CURRENT MINDUEL CANDIDATE"


def run(argv: list[str], cwd: Path, log: Path, env: dict[str, str], timeout_seconds: int = 1_800) -> int:
    with log.open("w", encoding="utf-8", errors="replace") as stream:
        try:
            result = subprocess.run(
                argv,
                cwd=cwd,
                env=env,
                stdout=stream,
                stderr=subprocess.STDOUT,
                text=True,
                check=False,
                timeout=timeout_seconds,
            )
            return result.returncode
        except subprocess.TimeoutExpired:
            stream.write(f"\nTIMEOUT: command exceeded {timeout_seconds} seconds\n")
            return 124


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--include-working-tree", action="store_true")
    parser.add_argument("--confirm")
    parser.add_argument("--evidence-dir", type=Path)
    args = parser.parse_args()
    dirty = bool(subprocess.run(["git", "status", "--porcelain"], cwd=ROOT, capture_output=True, text=True, check=True).stdout)
    if dirty and (not args.include_working_tree or args.confirm != CONFIRMATION):
        parser.error(f"dirty candidate requires --include-working-tree --confirm {CONFIRMATION!r}")
    stamp = datetime.now(timezone.utc).strftime("%Y%m%dT%H%M%SZ")
    evidence = (args.evidence_dir or ROOT / "build/evidence/clean-clone" / stamp).resolve()
    evidence.mkdir(parents=True, exist_ok=False)
    temp = Path(tempfile.mkdtemp(prefix="minduel-candidate-"))
    results = []
    try:
        staging, clone = temp / "staging", temp / "clean-clone"
        subprocess.run(["git", "clone", "--quiet", str(ROOT), str(staging)], check=True)
        remote_main = subprocess.run(
            ["git", "show-ref", "--verify", "--quiet", "refs/remotes/origin/main"], cwd=staging
        ).returncode == 0
        if remote_main:
            subprocess.run(["git", "branch", "main", "refs/remotes/origin/main"], cwd=staging, check=True)
        if dirty:
            patch = subprocess.run(["git", "diff", "--binary", "HEAD"], cwd=ROOT, capture_output=True, check=True).stdout
            subprocess.run(["git", "apply", "--binary", "--whitespace=nowarn", "-"], cwd=staging, input=patch, check=True)
            untracked = subprocess.run(["git", "ls-files", "--others", "--exclude-standard", "-z"], cwd=ROOT, capture_output=True, check=True).stdout.split(b"\0")
            for encoded in filter(None, untracked):
                relative = Path(os.fsdecode(encoded))
                if relative.parts and relative.parts[0] == "build":
                    continue
                source, target = ROOT / relative, staging / relative
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(source, target)
            subprocess.run(["git", "add", "-A"], cwd=staging, check=True)
            subprocess.run(["git", "-c", "user.name=Minduel Local Acceptance", "-c", "user.email=local-acceptance@minduel.invalid", "commit", "--quiet", "-m", "Ephemeral local-readiness candidate"], cwd=staging, check=True)
        candidate = subprocess.run(["git", "rev-parse", "HEAD"], cwd=staging, capture_output=True, text=True, check=True).stdout.strip()
        subprocess.run(["git", "clone", "--quiet", str(staging), str(clone)], check=True)
        clean = subprocess.run(["git", "status", "--porcelain"], cwd=clone, capture_output=True, text=True, check=True).stdout == ""
        if not clean:
            raise RuntimeError("candidate clone is not clean before dependency installation")
        env = os.environ.copy()
        env["PYTHONPATH"] = str(clone)
        jdk = Path.home() / ".jdks/temurin-25"
        if jdk.is_dir():
            env["JAVA_HOME"] = str(jdk)
            env["PATH"] = str(jdk / "bin") + os.pathsep + env.get("PATH", "")
        node = ROOT / "build/local-ci-tools/node"
        pnpm = ROOT / "build/local-ci-tools/pnpm-global"
        if node.is_dir() and pnpm.is_dir():
            env["PATH"] = str(pnpm) + os.pathsep + str(node) + os.pathsep + env.get("PATH", "")
        source_env = ROOT / ".env.local"
        if source_env.is_file():
            shutil.copy2(source_env, clone / ".env.local")
        python = ROOT / "build/local-ci-tools/python313/python.exe"
        if not python.is_file():
            raise RuntimeError("pinned Python 3.13 is missing at build/local-ci-tools/python313/python.exe")
        def ci(stage: str) -> list[str]:
            return [str(python), "scripts/local_ci.py", "--stage", stage, "--continue-on-error", "--evidence-dir", str(clone / "build/clean-clone-ci" / stage)]

        plan = [
            ("dependencies", ci("dependencies")),
            ("source", ci("source")),
            ("static", ci("static")),
            ("unit", ci("unit")),
            ("integration", ci("integration")),
            ("infrastructure", ci("infrastructure")),
            ("security", ci("security")),
            (
                "local-e2e",
                [
                    str(python),
                    "-c",
                    "import runpy,sys;sys.path.insert(0,'scripts');runpy.run_path('scripts/local_test.py',run_name='__main__')",
                ],
            ),
        ]
        for name, argv in plan:
            code = run(argv, clone, evidence / f"{name}.log", env)
            results.append({"name": name, "exitCode": code, "status": "PASS" if code == 0 else "FAIL"})
        ci_evidence = clone / "build/clean-clone-ci"
        if ci_evidence.is_dir():
            shutil.copytree(ci_evidence, evidence / "ci", dirs_exist_ok=True)
        local_test_evidence = clone / "build/evidence/local-test"
        if local_test_evidence.is_dir():
            shutil.copytree(local_test_evidence, evidence / "local-test", dirs_exist_ok=True)
        manifest = {"schemaVersion": "1.0", "candidateCommit": candidate, "cleanCloneVerified": clean, "results": results, "result": "PASS" if all(item["exitCode"] == 0 for item in results) else "FAIL"}
        (evidence / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        print(evidence)
        return 0 if manifest["result"] == "PASS" else 1
    finally:
        shutil.rmtree(temp, ignore_errors=True)


if __name__ == "__main__":
    raise SystemExit(main())
