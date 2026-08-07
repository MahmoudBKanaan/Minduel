from pathlib import Path
import struct


ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / "android/app/src/main"
RES = APP / "res"


def png_size(path: Path) -> tuple[int, int]:
    data = path.read_bytes()
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    assert data[12:16] == b"IHDR"
    return struct.unpack(">II", data[16:24])


def test_manifest_uses_adaptive_and_round_launcher_resources() -> None:
    manifest = (APP / "AndroidManifest.xml").read_text(encoding="utf-8")
    assert 'android:icon="@mipmap/ic_launcher"' in manifest
    assert 'android:roundIcon="@mipmap/ic_launcher_round"' in manifest
    assert 'android:label="@string/app_name"' in manifest
    assert '@drawable/ic_launcher"' not in manifest


def test_launcher_name_is_arabic_only_for_arabic_locales() -> None:
    default_strings = (RES / "values/strings.xml").read_text(encoding="utf-8")
    arabic_strings = (RES / "values-ar/strings.xml").read_text(encoding="utf-8")

    assert '<string name="app_name">Minduel</string>' in default_strings
    assert '<string name="app_name">مايندول</string>' in arabic_strings
    assert not any(
        path.parent.name.startswith("values-") and path.parent.name != "values-ar"
        for path in RES.glob("values-*/strings.xml")
        if 'name="app_name"' in path.read_text(encoding="utf-8")
    )


def test_launcher_assets_have_platform_density_sizes() -> None:
    expected = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    for directory, size in expected.items():
        assert png_size(RES / directory / "ic_launcher.png") == (size, size)
        assert png_size(RES / directory / "ic_launcher_round.png") == (size, size)


def test_adaptive_icon_uses_safe_scaled_foreground_and_monochrome_layer() -> None:
    assert png_size(RES / "drawable-nodpi/launcher_icon_foreground_art.png") == (432, 432)
    assert png_size(RES / "drawable-nodpi/launcher_icon_monochrome_art.png") == (432, 432)

    generator = (ROOT / "scripts/generate_android_launcher_icons.py").read_text(encoding="utf-8")
    assert "ADAPTIVE_CANVAS = 432" in generator
    assert "ADAPTIVE_SAFE_DIAMETER = 264" in generator

    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        adaptive = (RES / "mipmap-anydpi-v26" / name).read_text(encoding="utf-8")
        themed = (RES / "mipmap-anydpi-v33" / name).read_text(encoding="utf-8")
        assert '@drawable/ic_launcher_foreground' in adaptive
        assert '@color/launcher_icon_background' in adaptive
        assert '@drawable/ic_launcher_monochrome' in themed


def test_approved_source_icon_is_retained_for_reproducible_generation() -> None:
    assert (ROOT / "android/Assests/LauncherIcon-01.webp").is_file()
