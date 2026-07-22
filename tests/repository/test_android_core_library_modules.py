from pathlib import Path
import re

A=Path(__file__).resolve().parents[2]/"android"
EXPECTED={
 "core-designsystem":(":core:designsystem","minduel.android.library.compose"),
 "core-network":(":core:network","minduel.android.library"),
 "core-realtime":(":core:realtime","minduel.android.library"),
 "core-media":(":core:media","minduel.android.library"),
 "core-database":(":core:database","minduel.android.library.persistence"),
 "core-datastore":(":core:datastore","minduel.android.library"),
}

def test_modules_apply_only_assigned_convention_plugins():
 module_map=(A/"docs/module-map.md").read_text()
 for name,(logical,plugin) in EXPECTED.items():
  text=(A/name/"build.gradle.kts").read_text()
  assert re.findall(r'id\("([^"]+)"\)',text.split("dependencies",1)[0])==[plugin]
  assert f"|`{logical}` | `{plugin}` |" in module_map

def test_all_android_library_source_sets_exist():
 for name in EXPECTED:
  for source in ("src/main","src/test","src/androidTest"):
   assert (A/name/source).is_dir()
  assert (A/name/"src/main/AndroidManifest.xml").is_file()

def test_flattened_directories_are_mapped():
 text=(A/"settings.gradle.kts").read_text()
 for name,(logical,_) in EXPECTED.items():
  assert f'project("{logical}").projectDir = file("{name}")' in text

