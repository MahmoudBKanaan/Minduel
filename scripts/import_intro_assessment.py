"""Reproduce the ACP-2 migration and Android vector assets from the owner's source files.

The supplied pack is a candidate, explicitly selected by the owner; this does not
claim independent production approval or an Arabic translation.
"""
import hashlib
import json
import re
import uuid
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'The Intro Questions'
PACK = SOURCE / 'Minduel_ACP-2_128_Dimensional_Affinity_Items_Candidate_v0.2.json'
ICONS = ['extraversion', 'agreeableness', 'turn-taking', 'listening', 'directness',
         'debate comfort', 'consensus competition', 'humer', 'self-disclosure',
         'emotional stability', 'evidence', 'Conscientiousness', 'abstraction',
         'reflective speed', 'ambiguity tolerance', 'Openness', 'local-global',
         'practical theoretical', 'cultural interest', 'science interest',
         'philosophy interest', 'novelty seeking', 'structure flexibility',
         'tradition-change', 'individual community', 'technology interest',
         'society interest', 'creativity interest', 'daily-life interest',
         'entertainment interest', 'session intensity', 'session depth']

def uid(key):
    return str(uuid.uuid5(uuid.NAMESPACE_URL, 'minduel:acp2-v0.2:' + key))

def quote(value):
    return "'" + str(value).replace("'", "''") + "'"

def save(path, value):
    target = ROOT / path
    target.parent.mkdir(parents=True, exist_ok=True)
    temp = target.with_suffix(target.suffix + '.assessment.tmp')
    temp.write_bytes(value.encode('utf-8'))
    temp.replace(target)

def main():
    raw = PACK.read_bytes()
    pack = json.loads(raw)
    assert len(pack['dimensions']) == 32
    items = [item for dim in pack['dimensions'] for item in dim['items']]
    assert [int(item['id']) for item in items] == list(range(1, 129))
    assert all(len(dim['items']) == 4 for dim in pack['dimensions'])
    assert len(set(ICONS)) == 32
    version = uid('version')
    sql = [f"-- Generated from {PACK.name}; source SHA-256: {hashlib.sha256(raw).hexdigest()}",
           "-- Owner-configured candidate, not represented as independently production-approved.",
           "UPDATE minduel.assessment_version SET lifecycle='RETIRED' WHERE lifecycle='ACTIVE';",
           "UPDATE minduel.affinity_vector SET superseded_at=CURRENT_TIMESTAMP WHERE superseded_at IS NULL;",
           "ALTER TABLE minduel.assessment_version DROP CONSTRAINT ck_assessment_version_active_item_count;",
           "ALTER TABLE minduel.assessment_version ADD CONSTRAINT ck_assessment_version_active_item_count CHECK (lifecycle <> 'ACTIVE' OR expected_items=128);",
           "ALTER TABLE minduel.assessment_version DROP CONSTRAINT ck_assessment_version_active_approval;",
           "ALTER TABLE minduel.assessment_version ADD CONSTRAINT ck_assessment_version_active_approval CHECK (lifecycle <> 'ACTIVE' OR (published_at IS NOT NULL AND (approved_by IS NOT NULL OR algorithm_version='acp2-mean-v1')));",
           "ALTER TABLE minduel.assessment_item DROP CONSTRAINT ck_assessment_item_ordinal_range;",
           "ALTER TABLE minduel.assessment_item ADD CONSTRAINT ck_assessment_item_ordinal_range CHECK (ordinal BETWEEN 1 AND 128);",
           "ALTER TABLE minduel.assessment_progress DROP CONSTRAINT ck_assessment_progress_last_ordinal;",
           "ALTER TABLE minduel.assessment_progress ADD CONSTRAINT ck_assessment_progress_last_ordinal CHECK (last_ordinal BETWEEN 0 AND 128);",
           f"INSERT INTO minduel.assessment_version(id,semantic_version,lifecycle,expected_items,algorithm_version,content_hash,language) VALUES ('{version}','acp2-owner-0.2','DRAFT',128,'acp2-mean-v1','{hashlib.sha256(raw).hexdigest()}','en');"]
    for dim in pack['dimensions']:
        d = dim['id']
        key = re.sub('[^a-z0-9]+', '_', dim['name'].lower()).strip('_')
        group = re.sub('[^a-z0-9]+', '_', dim['group'].lower()).strip('_')
        sql.append(f"INSERT INTO minduel.affinity_dimension(id,stable_key,group_key,low_pole_key,high_pole_key,version) VALUES ({d},{quote(key)},{quote(group)},{quote(dim['minus_pole'])},{quote(dim['plus_pole'])},2) ON CONFLICT (id) DO UPDATE SET stable_key=EXCLUDED.stable_key,group_key=EXCLUDED.group_key,low_pole_key=EXCLUDED.low_pole_key,high_pole_key=EXCLUDED.high_pole_key,version=2;")
        for item in dim['items']:
            item_id = uid(item['id'])
            # API -1=A, +1=B; reverse exactly when plusOption is A.
            reverse = str(item['plusOption'] == 'A').lower()
            sql.append(f"INSERT INTO minduel.assessment_item(id,assessment_version_id,stable_key,ordinal,reverse_key,item_quality,lifecycle) VALUES ('{item_id}','{version}','acp2_{item['id']}',{int(item['id'])},{reverse},1,'ACTIVE');")
            wording_hash = hashlib.sha256((item['stem'] + item['optionA'] + item['optionB']).encode()).hexdigest()
            sql.append(f"INSERT INTO minduel.assessment_item_localisation(id,assessment_item_id,language,wording,option_a,option_b,wording_hash) VALUES ('{uid(item['id'] + '-en')}','{item_id}','en',{quote(item['stem'])},{quote(item['optionA'])},{quote(item['optionB'])},'{wording_hash}');")
            sql.append(f"INSERT INTO minduel.item_weight(assessment_item_id,dimension_id,weight) SELECT '{item_id}',n,CASE WHEN n={d} THEN 1 ELSE 0 END FROM generate_series(1,32) n;")
    sql.extend([
        f"UPDATE minduel.assessment_version SET lifecycle='ACTIVE',published_at=CURRENT_TIMESTAMP WHERE id='{version}';",
        "-- One policy used by both pre-game API status and server-side queue admission.",
        "CREATE FUNCTION minduel.assessment_game_ready(owner_id uuid) RETURNS boolean LANGUAGE sql STABLE SET search_path=pg_catalog,minduel AS $$",
        " SELECT COALESCE((SELECT p.status='COMPLETED' OR (SELECT count(*) FROM minduel.assessment_response r WHERE r.progress_id=p.id) >= LEAST(128,8*(1+(SELECT count(*) FROM minduel.battle_participant bp JOIN minduel.battle b ON b.id=bp.battle_id WHERE bp.account_id=owner_id AND b.state='COMPLETED' AND b.completed_at>=p.started_at))) FROM minduel.assessment_progress p JOIN minduel.assessment_version v ON v.id=p.assessment_version_id WHERE p.account_id=owner_id AND v.lifecycle='ACTIVE' AND v.expected_items=128 AND p.status IN ('IN_PROGRESS','COMPLETED') ORDER BY p.started_at DESC LIMIT 1),false);",
        "$$;",
        "REVOKE ALL ON FUNCTION minduel.assessment_game_ready(uuid) FROM PUBLIC;",
        "GRANT EXECUTE ON FUNCTION minduel.assessment_game_ready(uuid) TO minduel_app;"
    ])
    save('backend/application/src/main/resources/db/migration/V171__incremental_acp2_assessment.sql', '\n'.join(sql) + '\n')
    save('backend/assessment/src/main/resources/content/acp2-owner-0.2.json', raw.decode())
    manifest = []
    for dim, icon in zip(pack['dimensions'], ICONS):
        src = SOURCE / 'Questionaire Icons' / (icon + '.svg')
        tree = ET.parse(src)
        svg = tree.getroot()
        styles = ''.join(e.text or '' for e in svg.iter() if e.tag.endswith('style'))
        fills = dict(re.findall(r'\.(cls-\d+)\s*\{\s*fill:\s*([^;]+);\s*\}', styles))
        _, _, width, height = svg.attrib['viewBox'].split()
        vector = ET.Element('vector', {'xmlns:android': 'http://schemas.android.com/apk/res/android',
                'android:width': '64dp', 'android:height': '64dp',
                'android:viewportWidth': width, 'android:viewportHeight': height})
        for e in svg.iter():
            assert 'transform' not in e.attrib, f'Unsupported transform: {src}'
            kind = e.tag.split('}')[-1]
            if kind not in ('path', 'polygon'):
                continue
            fill = e.attrib.get('fill', fills.get(e.attrib.get('class'), '#000000')).strip()
            if fill == 'none':
                fill = '#00000000'
            assert re.fullmatch(r'#[\da-fA-F]{3,8}', fill), (src, fill)
            if len(fill) == 4:
                fill = '#' + ''.join(c * 2 for c in fill[1:])
            if kind == 'path':
                data = e.attrib['d']
            else:
                nums = re.findall(r'-?(?:\d*\.)?\d+', e.attrib['points'])
                data = 'M' + ','.join(nums[:2]) + ''.join('L' + ','.join(nums[i:i+2]) for i in range(2, len(nums), 2)) + 'Z'
            ET.SubElement(vector, 'path', {'android:fillColor': fill, 'android:pathData': data})
        resource = f'assessment_dimension_{dim["id"]:02d}'
        save(f'android/feature-assessment/src/main/res/drawable/{resource}.xml', ET.tostring(vector, encoding='unicode'))
        manifest.append({'dimensionId': dim['id'], 'name': dim['name'], 'iconSource': src.name, 'resource': resource})
    save('docs/engineering/assessment-dimension-icons.json', json.dumps(manifest, indent=2) + '\n')
    print('Generated 128 exact questions, 4096 weights, 32 dimensions and 32 vector assets.')

if __name__ == '__main__':
    main()
