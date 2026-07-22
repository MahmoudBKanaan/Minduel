#!/usr/bin/env python3
"""Fail when an approved dependency major is EOL, untracked or past its reviewed support horizon."""
from __future__ import annotations
import argparse,re,sys
from datetime import date
from pathlib import Path
from typing import Any
try:
 import yaml
except ImportError:
 yaml=None

def load(path:Path)->dict[str,Any]:
 if yaml is None: raise RuntimeError("PyYAML is required")
 value=yaml.safe_load(path.read_text(encoding="utf-8"))
 if not isinstance(value,dict): raise ValueError(f"{path}: expected mapping")
 return value

def approved_majors(versions:dict[str,Any])->dict[str,int]:
 result={}
 for component,value in versions.get("versions",{}).items():
  if isinstance(value,(str,int)):
   match=re.match(r"^v?(\d+)",str(value))
   if not match: raise ValueError(f"{component}: cannot determine approved major from {value!r}")
   result[component]=int(match.group(1))
 return result

def validate_support(versions:dict[str,Any],support:dict[str,Any],as_of:date)->list[str]:
 errors=[];approved=approved_majors(versions);entries=support.get("components")
 if not isinstance(entries,list): return ["support-date components must be a list"]
 indexed={}
 for index,item in enumerate(entries,1):
  if not isinstance(item,dict): errors.append(f"support row {index} must be a mapping");continue
  component=item.get("component")
  if not isinstance(component,str) or not component: errors.append(f"support row {index} missing component");continue
  if component in indexed: errors.append(f"duplicate support component: {component}")
  indexed[component]=item
 for component,major in sorted(approved.items()):
  item=indexed.get(component)
  if item is None: errors.append(f"{component}: approved major {major} has no support-date entry");continue
  if item.get("approved_major")!=major: errors.append(f"{component}: support major {item.get('approved_major')} does not match approved major {major}")
  if item.get("status")!="supported": errors.append(f"{component}: approved major {major} is end-of-life or unsupported")
  raw=item.get("verified_supported_through")
  try: horizon=date.fromisoformat(raw)
  except (TypeError,ValueError): errors.append(f"{component}: invalid verified support date: {raw!r}");continue
  if horizon<as_of: errors.append(f"{component}: approved major {major} support verification expired on {horizon.isoformat()}")
  if not isinstance(item.get("source"),str) or not item["source"].strip(): errors.append(f"{component}: support source is missing")
 for component in sorted(set(indexed)-set(approved)): errors.append(f"{component}: support entry has no approved version")
 return errors

def main(argv=None)->int:
 root=Path(__file__).resolve().parents[2]
 p=argparse.ArgumentParser(description=__doc__);p.add_argument("--versions",type=Path,default=root/"config/versions.yaml");p.add_argument("--support-dates",type=Path,default=root/"config/dependency-support-dates.yaml");p.add_argument("--as-of",type=date.fromisoformat,default=date.today());a=p.parse_args(argv)
 try: errors=validate_support(load(a.versions),load(a.support_dates),a.as_of)
 except (OSError,RuntimeError,ValueError) as exc: print(f"EOL check could not start: {exc}",file=sys.stderr);return 2
 for error in errors: print(f"ERROR: {error}",file=sys.stderr)
 return 1 if errors else 0
if __name__=="__main__": raise SystemExit(main())

