"""Source fidelity, asset mapping and public pre-game contract regression checks."""
import hashlib
import json
from pathlib import Path
import xml.etree.ElementTree as ET
import yaml

ROOT = Path(__file__).resolve().parents[2]

def test_exact_supplied_pack_is_packaged_without_synthetic_replacements():
    original = (ROOT / 'The Intro Questions/Minduel_ACP-2_128_Dimensional_Affinity_Items_Candidate_v0.2.json').read_bytes()
    deployed = (ROOT / 'backend/assessment/src/main/resources/content/acp2-owner-0.2.json').read_bytes()
    assert original == deployed
    pack = json.loads(original)
    assert len(pack['dimensions']) == 32
    assert all(len(d['items']) == 4 for d in pack['dimensions'])
    items = [i for d in pack['dimensions'] for i in d['items']]
    assert [int(i['id']) for i in items] == list(range(1, 129))
    sql = (ROOT / 'backend/application/src/main/resources/db/migration/V171__incremental_acp2_assessment.sql').read_text(encoding='utf-8')
    assert hashlib.sha256(original).hexdigest() in sql
    assert sql.count('INSERT INTO minduel.assessment_item(') == 128
    assert sql.count('INSERT INTO minduel.item_weight(') == 128
    for item in items:
        for field in ['stem', 'optionA', 'optionB']:
            assert item[field].replace("'", "''") in sql

def test_all_dimensions_have_the_supplied_vector_artwork():
    manifest = json.loads((ROOT / 'docs/engineering/assessment-dimension-icons.json').read_text())
    assert [d['dimensionId'] for d in manifest] == list(range(1, 33))
    assert len({d['iconSource'] for d in manifest}) == 32
    for dimension in manifest:
        source = ET.parse(ROOT / 'The Intro Questions/Questionaire Icons' / dimension['iconSource'])
        vector = ET.parse(ROOT / 'android/feature-assessment/src/main/res/drawable' / (dimension['resource'] + '.xml'))
        original_paths = [e.attrib['d'] for e in source.iter() if e.tag.endswith('path')]
        vector_paths = [e.attrib['{http://schemas.android.com/apk/res/android}pathData'] for e in vector.iter('path')]
        assert all(p in vector_paths for p in original_paths)

def test_progress_contract_distinguishes_batch_from_profile_completion():
    api = yaml.safe_load((ROOT / 'contracts/openapi/minduel-v1.yaml').read_text(encoding='utf-8'))
    schemas = api['components']['schemas']
    assert schemas['GetAssessmentResponse']['properties']['totalItems']['const'] == 128
    progress = schemas['AssessmentProgress']['properties']
    assert set(['serverRevision', 'complete', 'batchStartOrder', 'batchEndOrder', 'gameReady']) <= set(progress)
    assert schemas['AssessmentItem']['properties']['savedAnswer']['enum'] == [-1, 1, None]
    assert 'weight' not in str(schemas['AssessmentItem']).lower()
