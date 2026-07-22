from pathlib import Path
def test_release_manifest_generator_declares_all_kb_fields():
    text=Path(__file__).with_name('create_release_manifest.py').read_text(encoding='utf-8')
    for field in ('commit','tag','contractVersions','algorithmVersions','imageDigests','aabSha256','sbomSha256','configSha256','evidenceManifestSha256'): assert field in text
