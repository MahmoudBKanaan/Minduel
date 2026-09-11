#!/usr/bin/env python3
from __future__ import annotations
import argparse, fnmatch, re, sys
from datetime import date
from pathlib import Path
from typing import Any, NamedTuple
try:
    import yaml
except ImportError:
    yaml = None

SUFFIXES={".gradle",".kts",".kt",".java",".py",".js",".ts",".xml",".json",".yaml",".yml",".toml",".properties",".conf",".tf",".hcl",".sql",".env",".sh",".ps1"}
MANIFESTS={"pom.xml","requirements.txt","pyproject.toml","package.json","package-lock.json","gradle.lockfile","libs.versions.toml","build.gradle","build.gradle.kts"}

class Finding(NamedTuple):
    component_id: str
    path: str
    location: str
    approved_exception: bool=False

def load_policy(path: Path):
    if yaml is None: raise RuntimeError("PyYAML is required")
    return yaml.safe_load(path.read_text(encoding="utf-8"))

def valid_exception(item: dict[str,Any], component: str, relative: str)->bool:
    fields=("component_id","path_glob","reason","adr","approver_identity","expires_on")
    if not all(isinstance(item.get(x),str) and item[x].strip() for x in fields): return False
    if item["component_id"]!=component or not fnmatch.fnmatch(relative,item["path_glob"]): return False
    try: return date.fromisoformat(item["expires_on"])>=date.today()
    except ValueError: return False

def scan(policy: dict[str,Any], roots: list[Path])->list[Finding]:
    excluded=set(policy.get("scan_scope",{}).get("excluded_directories",[])); result=[]
    for root_arg in roots:
        root=root_arg.resolve(); candidates=[root] if root.is_file() else root.rglob("*")
        for path in candidates:
            if not path.is_file() or (path.name not in MANIFESTS and path.suffix.lower() not in SUFFIXES): continue
            if root.is_dir() and any(part in excluded for part in path.relative_to(root).parts): continue
            if path.name.startswith("test_") or path.name.endswith("_test.py"):
                continue
            if root.is_dir():
                parts=path.relative_to(root).parts
                if any(parts[i:i+2] in (("src","test"),("src","androidTest")) for i in range(len(parts)-1)):
                    continue
            relative=path.relative_to(root).as_posix() if root.is_dir() else path.name
            searchable=path.name+"\n"+path.read_text(encoding="utf-8",errors="replace")
            for component in policy.get("prohibited_components",[]):
                for pattern in component.get("patterns",[]):
                    hit=re.search(pattern,searchable,re.I)
                    if hit:
                        approved=any(isinstance(x,dict) and valid_exception(x,component["id"],relative) for x in policy.get("approved_exceptions",[]))
                        line=searchable[:hit.start()].count("\n")
                        result.append(Finding(component["id"],str(path),"filename" if line==0 else f"line {line}",approved)); break
    return result

def main(argv=None)->int:
    p=argparse.ArgumentParser(); p.add_argument("roots",nargs="+",type=Path); p.add_argument("--policy",type=Path,default=Path(__file__).resolve().parents[2]/"docs/security/prohibited-components.yaml"); a=p.parse_args(argv)
    try: findings=scan(load_policy(a.policy),a.roots)
    except (OSError,RuntimeError,ValueError) as e: print(f"scan could not start: {e}",file=sys.stderr); return 2
    for f in findings: print(f"{'APPROVED_EXCEPTION' if f.approved_exception else 'PROHIBITED'}: {f.component_id}: {f.path}: {f.location}")
    return 1 if any(not f.approved_exception for f in findings) else 0
if __name__=="__main__": raise SystemExit(main())
