#!/usr/bin/env python3
from __future__ import annotations
import argparse, hashlib, json, re
from pathlib import Path

def digest(path: Path) -> str: return hashlib.sha256(path.read_bytes()).hexdigest()
def main() -> int:
    p=argparse.ArgumentParser(); p.add_argument('--commit',required=True); p.add_argument('--tag',required=True); p.add_argument('--algorithm-versions',required=True); p.add_argument('--backend-image',required=True); p.add_argument('--admin-image',required=True); p.add_argument('--aab',type=Path,required=True); p.add_argument('--sbom',type=Path,required=True); p.add_argument('--config',type=Path,required=True); p.add_argument('--evidence-manifest',type=Path,required=True); p.add_argument('--output',type=Path,required=True); a=p.parse_args()
    if not re.fullmatch(r'[0-9a-f]{40}',a.commit) or not re.fullmatch(r'v[0-9][A-Za-z0-9._-]*',a.tag): raise SystemExit('immutable commit and release tag required')
    for image in (a.backend_image,a.admin_image):
        if not re.search(r'@sha256:[0-9a-f]{64}$',image): raise SystemExit('image references must be digest pinned')
    openapi=(Path('contracts/openapi/minduel-v1.yaml').read_text(encoding='utf-8')); contract=re.search(r'^  version:\s*([^\s]+)',openapi,re.M)
    algorithms=json.loads(a.algorithm_versions)
    if not isinstance(algorithms,dict) or not algorithms: raise SystemExit('algorithm versions must be a non-empty JSON object')
    payload={'schemaVersion':'1.0','commit':a.commit,'tag':a.tag,'contractVersions':{'openapi':contract.group(1) if contract else 'unknown'},'algorithmVersions':algorithms,'imageDigests':{'backend':a.backend_image,'admin':a.admin_image},'aabSha256':digest(a.aab),'sbomSha256':digest(a.sbom),'configSha256':digest(a.config),'evidenceManifestSha256':digest(a.evidence_manifest)}
    a.output.parent.mkdir(parents=True,exist_ok=True); a.output.write_text(json.dumps(payload,indent=2,sort_keys=True)+'\n',encoding='utf-8'); return 0
if __name__=='__main__': raise SystemExit(main())
