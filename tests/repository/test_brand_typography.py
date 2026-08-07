from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
ANDROID = ROOT / "android"
ADMIN = ROOT / "admin-web"


def test_only_approved_font_assets_are_bundled() -> None:
    android_fonts = ANDROID / "core-designsystem/src/main/res/font"
    admin_fonts = ADMIN / "public/fonts"

    assert {path.name for path in android_fonts.iterdir() if path.is_file()} == {
        "ge_ss_two_medium.otf",
        "girls_marks.otf",
    }
    assert {path.name for path in admin_fonts.iterdir() if path.is_file()} == {
        "ge-ss-two-medium.otf",
        "girls-marks.otf",
    }


def test_android_uses_only_minduel_font_families() -> None:
    forbidden = (
        "FontFamily.Cursive",
        "FontFamily.SansSerif",
        "FontFamily.Serif",
        "FontFamily.Monospace",
        "FontFamily.Default",
    )
    sources = "\n".join(
        path.read_text(encoding="utf-8")
        for path in ANDROID.rglob("*.kt")
        if "build" not in path.parts
    )
    for declaration in forbidden:
        assert declaration not in sources

    theme = (
        ANDROID
        / "core-designsystem/src/main/kotlin/com/minduel/core/designsystem/MinduelDesignTokens.kt"
    ).read_text(encoding="utf-8")
    assert "R.font.girls_marks" in theme
    assert "R.font.ge_ss_two_medium" in theme
    assert "LocalMinduelFontFamily provides fontFamily" in theme


def test_admin_uses_only_script_specific_brand_fonts() -> None:
    css = "\n".join(path.read_text(encoding="utf-8") for path in (ADMIN / "src").rglob("*.css"))
    for forbidden in (
        "Inter",
        "Noto Sans Arabic",
        "Segoe UI",
        "Tahoma",
        "Arial",
        "sans-serif",
        "SFMono-Regular",
        "Consolas",
        "Liberation Mono",
        "monospace",
    ):
        assert forbidden not in css

    assert 'url("/fonts/girls-marks.otf")' in css
    assert 'url("/fonts/ge-ss-two-medium.otf")' in css
    assert '--font-sans: "Minduel App";' in css
    assert '--font-mono: "Minduel App";' in css
