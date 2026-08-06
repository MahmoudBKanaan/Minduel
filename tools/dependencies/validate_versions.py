#!/usr/bin/env python3
"""Validate governed dependency versions and prohibit dynamic version syntax."""
from __future__ import annotations
import argparse, json, re, sys
from pathlib import Path
from typing import Any
try:
 import yaml
except ImportError:
 yaml=None

MANIFEST_NAMES={"build.gradle","build.gradle.kts","settings.gradle","settings.gradle.kts","gradle-wrapper.properties","libs.versions.toml","package.json","package-lock.json","pnpm-lock.yaml","Dockerfile","docker-compose.yml","docker-compose.yaml","pom.xml","pyproject.toml","requirements.txt"}
MANIFEST_SUFFIXES={".gradle",".kts",".toml",".tf"}
EXCLUDED={".git","build","docs","tests","tools","node_modules",".gradle"}
BANNED_WORDS=re.compile(r"(?i)(?:^|[^A-Za-z])(latest|snapshot)(?:$|[^A-Za-z])")
RANGE_TOKEN=re.compile(r"(?:\^|~|\*|\bx\b|\bX\b|\|\||>=|<=|>|<|\[[^\]]*,[^\]]*\]|\([^)]*,[^)]*\))")

KEY_ALIASES={
 "kotlin":"kotlin","android_gradle_plugin":"android_gradle_plugin","agp":"android_gradle_plugin",
 "gradle":"gradle","java":"java","spring_boot":"spring_boot","spring-boot":"spring_boot",
 "postgres":"postgresql","postgresql":"postgresql","redis":"redis",
 "livekit_server":"livekit_server","livekit-server":"livekit_server",
 "livekit_android":"livekit_android","livekit-android":"livekit_android",
 "ksp":"ksp","hilt":"hilt",
 "node":"node","nodejs":"node","pnpm":"pnpm","react":"react",
}

def load_yaml(path:Path)->dict[str,Any]:
 if yaml is None: raise RuntimeError("PyYAML is required")
 value=yaml.safe_load(path.read_text(encoding="utf-8"))
 if not isinstance(value,dict): raise ValueError(f"{path}: expected mapping")
 return value

def approved_versions(config:dict[str,Any])->dict[str,set[str]]:
 versions=config.get("versions",{}); result={}
 for key,value in versions.items():
  if isinstance(value,(str,int)): result[key]={str(value)}
 for key,value in config.get("android_dependencies",{}).items():
  if isinstance(value,(str,int)): result[key]={str(value)}
 for item in config.get("approved_patches",[]):
  required=("component","version","adr","approver_identity","reason")
  if not isinstance(item,dict) or not all(isinstance(item.get(k),str) and item[k].strip() for k in required):
   raise ValueError("approved patch is missing component, version, ADR, approver identity or reason")
  component=item["component"]
  if component not in result: raise ValueError(f"approved patch has unknown component: {component}")
  result[component].add(item["version"])
 return result

def dynamic_error(value:str)->str|None:
 value=value.strip()
 if not value: return "empty version"
 if value=="+" or "+" in value: return "dynamic '+' version"
 if BANNED_WORDS.search(value): return "latest/SNAPSHOT version"
 if RANGE_TOKEN.search(value): return "version range"
 return None

def check_version(component:str,value:str,approved:dict[str,set[str]],label:str)->list[str]:
 error=dynamic_error(value)
 if error: return [f"{label}: {component}: {error}: {value}"]
 if component in approved and value.lstrip("v") not in approved[component]:
  return [f"{label}: {component} version {value} is not approved"]
 return []

def validate_package_json(path:Path,data:dict[str,Any],approved:dict[str,set[str]])->list[str]:
 errors=[]
 engines=data.get("engines",{})
 if isinstance(engines,dict) and "node" in engines: errors+=check_version("node",str(engines["node"]),approved,str(path))
 manager=data.get("packageManager")
 if isinstance(manager,str) and manager.startswith("pnpm@"): errors+=check_version("pnpm",manager.split("@",1)[1],approved,str(path))
 for group in ("dependencies","devDependencies","peerDependencies","optionalDependencies"):
  values=data.get(group,{})
  if isinstance(values,dict):
   for name,value in values.items():
    issue=dynamic_error(str(value))
    if issue: errors.append(f"{path}: {name}: {issue}: {value}")
    if name=="react": errors+=check_version("react",str(value),approved,str(path))
 return errors

def validate_containers(path:Path,text:str,approved:dict[str,set[str]])->list[str]:
 errors=[]
 args=dict(re.findall(r"(?im)^\s*ARG\s+([A-Za-z_][A-Za-z0-9_]*)=([^\s]+)",text))
 images=[]
 images += re.findall(r"(?im)^\s*FROM\s+([^\s]+)",text)
 images += re.findall(r'(?im)^\s*image:\s*["\']?([^\s"\']+)',text)
 for image in images:
  variable=re.fullmatch(r"\$\{([A-Za-z_][A-Za-z0-9_]*)\}",image)
  if variable and variable.group(1) in args:
   image=args[variable.group(1)]
  reference=image.split("@",1)[0]
  last=reference.rsplit("/",1)[-1]
  if ":" not in last:
   errors.append(f"{path}: unpinned container image: {image}"); continue
  name,tag=last.rsplit(":",1)
  issue=dynamic_error(tag)
  if issue: errors.append(f"{path}: unpinned container tag {image}: {issue}"); continue
  full_name=reference.rsplit(":",1)[0].lower()
  component=next((c for token,c in (("postgres","postgresql"),("redis","redis"),("livekit","livekit_server")) if token in full_name),None)
  if component: errors+=check_version(component,tag,approved,str(path))
 return errors

def validate_text_versions(path:Path,text:str,approved:dict[str,set[str]])->list[str]:
 errors=[]
 plugin_components={
  "com.android.application":"android_gradle_plugin",
  "com.android.library":"android_gradle_plugin",
  "org.jetbrains.kotlin.android":"kotlin",
  "org.jetbrains.kotlin.plugin.compose":"kotlin",
  "com.google.devtools.ksp":"ksp",
  "com.google.dagger.hilt.android":"hilt",
 }
 for plugin,value in re.findall(r'id\(["\']([^"\']+)["\']\)\s+version\s+["\']([^"\']+)["\']',text):
  if plugin in plugin_components: errors+=check_version(plugin_components[plugin],value,approved,str(path))
 for value in re.findall(r"(?is)<version>\s*([^<]+?)\s*</version>",text):
  issue=dynamic_error(value)
  if issue: errors.append(f"{path}: Maven version: {issue}: {value}")
 for value in re.findall(r'(?i)(?:implementation|api|compileOnly|runtimeOnly|testImplementation)\s*\(\s*["\'][^:"\']+:[^:"\']+:([^"\']+)["\']',text):
  issue=dynamic_error(value)
  if issue: errors.append(f"{path}: Gradle dependency version: {issue}: {value}")
 for value in re.findall(r'(?i)\bversion\s+["\']([^"\']+)["\']',text):
  issue=dynamic_error(value)
  if issue: errors.append(f"{path}: plugin version: {issue}: {value}")
 for match in re.finditer(r'(?im)^\s*(kotlin|ksp|hilt|agp|android_gradle_plugin|gradle|java|spring[_-]?boot|postgres(?:ql)?|redis|livekit[_-]?(?:server|android)|node(?:js)?|pnpm|react)\s*[=:]\s*["\']?([A-Za-z0-9.+~^*<>=|()\[\],-]+)["\']?\s*$',text):
  raw,value=match.groups(); key=raw.lower().replace("-","_")
  key={"spring_boot":"spring_boot","postgres":"postgresql","nodejs":"node"}.get(key,key)
  errors+=check_version(KEY_ALIASES.get(key,key),value,approved,str(path))
 for match in re.finditer(r'(?im)distributionUrl=.*gradle-([0-9A-Za-z.+-]+)-(?:bin|all)\.zip',text):
  errors+=check_version("gradle",match.group(1),approved,str(path))
 for value in re.findall(r'(?im)^\s*version\s*=\s*["\']([^"\']+)["\']',text):
  issue=dynamic_error(value)
  if issue: errors.append(f"{path}: {issue}: {value}")
 return errors

def validate_manifest(path:Path,approved:dict[str,set[str]])->list[str]:
 text=path.read_text(encoding="utf-8",errors="replace")
 errors=validate_containers(path,text,approved)
 # Lockfiles legitimately contain peer-engine compatibility ranges. The root package manifest
 # and the lockfile integrity/frozen-install gates govern requested versions; treating transitive
 # peer metadata as an application version declaration creates false positives.
 if path.name not in {"pnpm-lock.yaml","package-lock.json"}:
  errors+=validate_text_versions(path,text,approved)
 if path.name=="package.json":
  try: errors+=validate_package_json(path,json.loads(text),approved)
  except json.JSONDecodeError as exc: errors.append(f"{path}: invalid JSON: {exc}")
 return errors

def find_manifests(roots:list[Path])->list[Path]:
 found=set()
 for root in roots:
  root=root.resolve(); candidates=[root] if root.is_file() else root.rglob("*")
  for path in candidates:
   if not path.is_file(): continue
   if root.is_dir() and any(part in EXCLUDED for part in path.relative_to(root).parts): continue
   if path.name in MANIFEST_NAMES or path.suffix.lower() in MANIFEST_SUFFIXES: found.add(path)
 return sorted(found)

def main(argv=None)->int:
 root=Path(__file__).resolve().parents[2]
 p=argparse.ArgumentParser(description=__doc__);p.add_argument("roots",nargs="*",type=Path,default=[root]);p.add_argument("--versions",type=Path,default=root/"config/versions.yaml");a=p.parse_args(argv)
 try:
  approved=approved_versions(load_yaml(a.versions));errors=[]
  for manifest in find_manifests(a.roots): errors+=validate_manifest(manifest,approved)
 except (OSError,RuntimeError,ValueError) as exc: print(f"version validation could not start: {exc}",file=sys.stderr);return 2
 for error in errors: print(f"ERROR: {error}",file=sys.stderr)
 return 1 if errors else 0
if __name__=="__main__": raise SystemExit(main())
