from copy import deepcopy
from datetime import date,timedelta
from pathlib import Path
import importlib.util
HERE=Path(__file__).parent; SPEC=importlib.util.spec_from_file_location("scanner",HERE/"scan_prohibited_components.py"); S=importlib.util.module_from_spec(SPEC); SPEC.loader.exec_module(S)
POLICY=Path(__file__).resolve().parents[2]/"docs/security/prohibited-components.yaml"
def policy(): return S.load_policy(POLICY)
def test_negative_fixture_is_allowed(): assert S.scan(policy(),[HERE/"fixtures/negative"])==[]
def test_positive_fixture_is_rejected():
    found=S.scan(policy(),[HERE/"fixtures/positive"])
    assert {x.component_id for x in found}=={"AI_SCORING","CALL_RECORDING"}
    assert all(not x.approved_exception for x in found)
def test_approved_exception_is_recognised():
    p=deepcopy(policy()); p["approved_exceptions"]=[{"component_id":"AI_SCORING","path_glob":"prohibited.yaml","reason":"fixture","adr":"ADR-TEST","approver_identity":"security@example.invalid","expires_on":(date.today()+timedelta(days=1)).isoformat()}]
    assert any(x.approved_exception for x in S.scan(p,[HERE/"fixtures/positive/prohibited.yaml"]) if x.component_id=="AI_SCORING")
def test_expired_exception_is_rejected():
    p=deepcopy(policy()); p["approved_exceptions"]=[{"component_id":"AI_SCORING","path_glob":"prohibited.yaml","reason":"fixture","adr":"ADR-TEST","approver_identity":"security@example.invalid","expires_on":(date.today()-timedelta(days=1)).isoformat()}]
    assert all(not x.approved_exception for x in S.scan(p,[HERE/"fixtures/positive/prohibited.yaml"]))
def test_cli_exit_codes(): assert S.main(["--policy",str(POLICY),str(HERE/"fixtures/positive")])==1 and S.main(["--policy",str(POLICY),str(HERE/"fixtures/negative")])==0

def test_test_modules_are_out_of_scope(tmp_path):
    fixture=tmp_path/"test_feature.py"
    fixture.write_text("AI_SCORING = True",encoding="utf-8")
    assert S.scan(policy(),[tmp_path])==[]
