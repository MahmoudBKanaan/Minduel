from copy import deepcopy
from datetime import date
from pathlib import Path
import importlib.util
HERE=Path(__file__).parent;SPEC=importlib.util.spec_from_file_location("eol",HERE/"check_eol.py");E=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(E)
def documents(status="supported",through="2026-10-18",major=25):
 return ({"versions":{"java":"25"}},{"components":[{"component":"java","approved_major":major,"status":status,"verified_supported_through":through,"source":"vendor lifecycle"}]})
def test_current_supported_major_passes():
 versions,support=documents();assert E.validate_support(versions,support,date(2026,7,18))==[]
def test_end_of_life_status_fails():
 versions,support=documents(status="end-of-life");assert any("end-of-life or unsupported" in x for x in E.validate_support(versions,support,date(2026,7,18)))
def test_expired_support_horizon_fails():
 versions,support=documents(through="2026-07-17");assert any("expired" in x for x in E.validate_support(versions,support,date(2026,7,18)))
def test_missing_support_entry_fails():
 assert any("no support-date entry" in x for x in E.validate_support({"versions":{"java":"25"}},{"components":[]},date(2026,7,18)))
def test_mismatched_major_fails():
 versions,support=documents(major=21);assert any("does not match" in x for x in E.validate_support(versions,support,date(2026,7,18)))
def test_missing_source_fails():
 versions,support=documents();del support["components"][0]["source"];assert any("source is missing" in x for x in E.validate_support(versions,support,date(2026,7,18)))

