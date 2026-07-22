from pathlib import Path
import re
A=Path(__file__).resolve().parents[2]/"android";M=A/"core-common"
def test_core_common_applies_only_assigned_convention():
 build=(M/"build.gradle.kts").read_text();plugins=re.findall(r'id\("([^"]+)"\)',build.split("dependencies",1)[0])
 assert plugins==["minduel.kotlin.library"]
 assert "| `:core-common` | `minduel.kotlin.library` |" in (A/"docs/module-map.md").read_text()
def test_core_common_has_jvm_source_sets_only():
 assert (M/"src/main/kotlin/com/minduel/core/common/Outcome.kt").is_file()
 assert (M/"src/test/kotlin/com/minduel/core/common/OutcomeTest.kt").is_file()
 assert not (M/"src/androidTest").exists()
def test_core_common_is_included_and_convention_registered():
 assert '":core-common"' in (A/"settings.gradle.kts").read_text()
 assert 'id = "minduel.kotlin.library"' in (A/"build-logic/build.gradle.kts").read_text()
