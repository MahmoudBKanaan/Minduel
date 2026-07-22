#!/usr/bin/env python3
"""Write deterministic SHA-256 manifests in every evidence directory."""
from __future__ import annotations
import argparse, hashlib, json, os
from pathlib import Path
import tempfile

MANIFEST_NAME=".sha256-manifest.json"

def sha256(path: Path)->str:
    h=hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda:f.read(1024*1024),b""): h.update(chunk)
    return h.hexdigest()

def manifest_for(directory: Path)->dict:
    files=[]
    for path in sorted(directory.iterdir(),key=lambda p:p.name):
        if path.is_file() and path.name!=MANIFEST_NAME:
            files.append({"artifact":path.name,"bytes":path.stat().st_size,"sha256":sha256(path)})
    return {"schema_version":"1.0","directory":directory.name,"algorithm":"SHA-256","artifacts":files}

def write_one(directory: Path)->Path:
    target=directory/MANIFEST_NAME
    payload=(json.dumps(manifest_for(directory),indent=2,sort_keys=True)+"\n").encode()
    fd,name=tempfile.mkstemp(prefix=".manifest-",dir=directory)
    try:
        with os.fdopen(fd,"wb") as stream: stream.write(payload)
        os.replace(name,target)
    finally:
        if os.path.exists(name): os.unlink(name)
    return target

def write_manifests(root: Path)->list[Path]:
    root=root.resolve()
    if not root.is_dir(): raise ValueError(f"not a directory: {root}")
    directories=[root]+sorted((p for p in root.rglob("*") if p.is_dir()),key=lambda p:(len(p.parts),str(p)))
    return [write_one(d) for d in directories]

def main(argv=None)->int:
    p=argparse.ArgumentParser(description=__doc__); p.add_argument("evidence_directory",type=Path); a=p.parse_args(argv)
    try: written=write_manifests(a.evidence_directory)
    except (OSError,ValueError) as e: print(f"evidence manifest failed: {e}"); return 1
    for path in written: print(path)
    return 0
if __name__=="__main__": raise SystemExit(main())

