import csv
from pathlib import Path

MATRIX=Path(__file__).resolve().parents[2]/"docs/engineering/compatibility-matrix.csv"

def rows():
 with MATRIX.open(newline="",encoding="utf-8") as stream:
  return list(csv.DictReader(stream))

def test_android_api_28_through_36_are_each_present_once():
 values=rows()
 assert [int(row["android_api"]) for row in values]==list(range(28,37))
 assert len(values)==9

def test_every_row_has_reference_device_and_approved_stack():
 for row in rows():
  assert row["reference_device_profile"]
  assert row["execution"] in {"Physical","Emulator and physical"}
  assert row["jdk"]=="25"
  assert row["spring_boot"]=="4.1"
  assert row["postgresql"]=="18"
  assert row["redis"]=="8.8"
  assert row["livekit_server"]=="1.12"
  assert row["livekit_android_sdk"]=="2.27"
  assert row["release_status"]=="PLANNED"

def test_matrix_includes_accessibility_localisation_audio_and_battle_coverage():
 scenarios=" ".join(row["required_scenarios"] for row in rows())
 for required in ("TalkBack","RTL","audio","battle"):
  assert required.lower() in scenarios.lower()

