import json
from pathlib import Path

CONFIG=Path(__file__).resolve().parents[2]/".github/renovate.json"

def load():
 return json.loads(CONFIG.read_text(encoding="utf-8"))

def test_patch_updates_are_grouped_and_never_auto_merged():
 config=load()
 assert config["automerge"] is False
 rules=config["packageRules"]
 grouped=[rule for rule in rules if rule.get("groupName")=="approved patch updates"]
 assert len(grouped)==1
 assert {"patch","digest","pin","pinDigest"}<=set(grouped[0]["matchUpdateTypes"])
 assert grouped[0]["automerge"] is False

def test_sensitive_dependency_domains_each_forbid_auto_merge():
 rules=load()["packageRules"]
 expected={
  "authentication":"authentication dependencies",
  "media":"media dependencies",
  "database":"database dependencies",
  "cryptography":"cryptography dependencies",
  "build-tool":"build tools",
 }
 for label,description in expected.items():
  matches=[rule for rule in rules if description in rule["description"].lower()]
  assert len(matches)==1
  assert matches[0]["automerge"] is False
  assert label in matches[0]["addLabels"]

def test_all_renovate_rules_explicitly_disable_auto_merge():
 assert all(rule.get("automerge") is False for rule in load()["packageRules"])

