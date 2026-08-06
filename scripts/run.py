#!/usr/bin/env python3
"""Shared command plan for Minduel Bash and PowerShell wrappers."""
from __future__ import annotations
import os, subprocess, sys
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
PLANS={
 "bootstrap":[
  (ROOT,["java","--version"]),(ROOT,["node","--version"]),(ROOT,["pnpm","--version"]),
  (ROOT,["python","--version"]),(ROOT,["terraform","version"]),
  (ROOT,["python","tools/traceability/validate_traceability.py"]),
  (ROOT,["python","tools/release/validate_release_gates.py"]),
 ],
 "build-all":[
  (ROOT/"android",["./gradlew","--no-daemon","assemble"]),
  (ROOT/"backend",["./gradlew","--no-daemon","assemble","-x","test"]),
  (ROOT,["pnpm","--dir","admin-web","build"]),
  (ROOT,["terraform","-chdir=infrastructure","fmt","-check","-recursive"]),
 ],
 "test-all":[
  (ROOT,["python","-m","pytest","tests"]),
  (ROOT,["python","-m","pytest","tools/traceability"]),
  (ROOT,["python","-m","pytest","tools/release"]),
  (ROOT,["python","-m","pytest","tools/policy"]),
  (ROOT,["python","-m","pytest","tools/evidence"]),
  (ROOT,["python","-m","pytest","tools/containers"]),
  (ROOT/"android",["./gradlew","--no-daemon","test"]),
  (ROOT/"backend",["./gradlew","--no-daemon","test"]),
  (ROOT,["pnpm","--dir","admin-web","test"]),
  (ROOT,["terraform","-chdir=infrastructure","test"]),
 ],
 "lint-all":[
  (ROOT,["python","tools/traceability/validate_traceability.py"]),
  (ROOT,["python","tools/release/validate_release_gates.py"]),
  (ROOT/"android",["./gradlew","--no-daemon","lint"]),
  (ROOT/"backend",["./gradlew","--no-daemon","check","-x","test"]),
  (ROOT,["pnpm","--dir","admin-web","lint"]),
  (ROOT,["terraform","-chdir=infrastructure","fmt","-check","-recursive"]),
 ],
 "scan-all":[
  (ROOT,["python","tools/policy/scan_prohibited_components.py","."]),
  (ROOT,["python","scripts/verify-no-ai-scoring.py","."]),
  (ROOT,["python","scripts/verify-no-scope-expansion.py","."]),
  (ROOT/"android",["./gradlew","--no-daemon","dependencyCheckAnalyze"]),
  (ROOT/"backend",["./gradlew","--no-daemon","dependencyCheckAnalyze"]),
  (ROOT,["pnpm","--dir","admin-web","audit","--audit-level","high"]),
  (ROOT,["terraform","-chdir=infrastructure","validate"]),
 ],
 "start-local":[
  (ROOT,["docker","compose","-f","infrastructure/local/docker-compose.yml","up","-d","--wait"]),
 ],
 "stop-local":[
  (ROOT,["docker","compose","-f","infrastructure/local/docker-compose.yml","down","--remove-orphans"]),
 ],
 "reset-local":[
  (ROOT,["docker","compose","-f","infrastructure/local/docker-compose.yml","down","--volumes","--remove-orphans"]),
 ],
 "verify-release":[
  (ROOT,["python","scripts/run.py","lint-all"]),
  (ROOT,["python","scripts/run.py","scan-all"]),
  (ROOT,["python","scripts/run.py","build-all"]),
  (ROOT,["python","scripts/run.py","test-all"]),
  (ROOT,["python","tools/dependencies/check_eol.py"]),
  (ROOT,["python","tools/release/validate_release_gates.py","--require-ready"]),
  (ROOT,["python","tools/evidence/write_evidence_manifest.py","build/evidence/{releaseId}"]),
 ],
}
PLAN_HELP={
 "bootstrap":"verify pinned tools and governance prerequisites",
 "build-all":"build Android, backend, admin web and validate infrastructure formatting",
 "test-all":"run governance and project test suites",
 "lint-all":"run governance validation and project linters",
 "scan-all":"scan prohibited components, dependencies and infrastructure",
 "start-local":"start the local Docker Compose topology",
 "stop-local":"stop the local Docker Compose topology without deleting volumes",
 "reset-local":"delete the local Docker Compose topology and volumes (confirmation required)",
 "verify-release":"run all release verification for one release ID",
}
def execute(plan:str, release_id:str|None=None)->int:
 if plan=="reset-local" and os.environ.get("MINDUEL_CONFIRM_RESET")!="YES":
  print("ERROR: reset-local deletes local volumes; set MINDUEL_CONFIRM_RESET=YES",file=sys.stderr)
  return 1
 for cwd,template in PLANS[plan]:
  command=[part.replace("{releaseId}",release_id or "") for part in template]
  if not cwd.is_dir():
   print(f"ERROR: required directory is missing: {cwd}",file=sys.stderr); return 1
  print(f"+ [{cwd}] {' '.join(command)}",flush=True)
  try: completed=subprocess.run(command,cwd=cwd,check=False)
  except OSError as exc: print(f"ERROR: {exc}",file=sys.stderr); return 1
  if completed.returncode!=0: return completed.returncode or 1
 return 0
def main(argv=None)->int:
 args=sys.argv[1:] if argv is None else argv
 if len(args)==2 and args[0] in PLANS and args[1]=="--help":
  print(f"{args[0]}: {PLAN_HELP[args[0]]}")
  return 0
 if not args or args[0] not in PLANS:
  print("usage: run.py <plan> [releaseId-for-verify-release]",file=sys.stderr); return 2
 if args[0]=="verify-release":
  if len(args)!=2 or not args[1].strip() or any(x in args[1] for x in ("/","\\","..")):
   print("usage: run.py verify-release <safe-releaseId>",file=sys.stderr); return 2
  return execute(args[0],args[1])
 if len(args)!=1:
  print("usage: run.py <plan>",file=sys.stderr); return 2
 return execute(args[0])
if __name__=="__main__": raise SystemExit(main())
