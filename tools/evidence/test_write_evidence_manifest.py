import hashlib, importlib.util, json
from pathlib import Path
HERE=Path(__file__).parent; SPEC=importlib.util.spec_from_file_location("writer",HERE/"write_evidence_manifest.py"); W=importlib.util.module_from_spec(SPEC); SPEC.loader.exec_module(W)
def test_writes_manifest_for_every_directory(tmp_path):
 (tmp_path/"Security").mkdir(); (tmp_path/"Security"/"scan.json").write_bytes(b"scan"); (tmp_path/"root.txt").write_text("root")
 written=W.write_manifests(tmp_path)
 assert {p.parent for p in written}=={tmp_path,tmp_path/"Security"}
def test_hash_and_metadata_are_exact(tmp_path):
 artifact=tmp_path/"result.bin"; artifact.write_bytes(b"evidence"); W.write_manifests(tmp_path)
 data=json.loads((tmp_path/W.MANIFEST_NAME).read_text())
 assert data["algorithm"]=="SHA-256"
 assert data["artifacts"]==[{"artifact":"result.bin","bytes":8,"sha256":hashlib.sha256(b"evidence").hexdigest()}]
def test_output_is_deterministic_and_excludes_itself(tmp_path):
 (tmp_path/"a.txt").write_text("a"); W.write_manifests(tmp_path); first=(tmp_path/W.MANIFEST_NAME).read_bytes(); W.write_manifests(tmp_path)
 assert (tmp_path/W.MANIFEST_NAME).read_bytes()==first
 assert W.MANIFEST_NAME not in [x["artifact"] for x in json.loads(first)["artifacts"]]
def test_missing_directory_returns_one(tmp_path): assert W.main([str(tmp_path/"missing")])==1

