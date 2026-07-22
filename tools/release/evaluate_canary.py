#!/usr/bin/env python3
from __future__ import annotations
import argparse, json
from pathlib import Path

LIMITS = {"errorRate": 0.01, "apiLatencyP95Ms": 300, "battleIntegrityFailures": 0, "mediaJoinP95Ms": 3000}
def evaluate(metrics: dict) -> dict:
    failures=[]
    if metrics.get("healthy") is not True: failures.append("health")
    for name, limit in LIMITS.items():
        value=metrics.get(name)
        if not isinstance(value,(int,float)) or value > limit: failures.append(name)
    return {"schemaVersion":"1.0","outcome":"FAIL" if failures else "PASS","thresholds":LIMITS,"observed":metrics,"failedThresholds":failures}
def main()->int:
    p=argparse.ArgumentParser(); p.add_argument('metrics',type=Path); p.add_argument('--output',type=Path,required=True); a=p.parse_args()
    result=evaluate(json.loads(a.metrics.read_text(encoding='utf-8'))); a.output.parent.mkdir(parents=True,exist_ok=True); a.output.write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8'); return 1 if result['outcome']=='FAIL' else 0
if __name__=='__main__': raise SystemExit(main())
