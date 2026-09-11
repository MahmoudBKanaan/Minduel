from pathlib import Path

from PIL import Image


ROOT = Path(__file__).resolve().parents[2]
MAX_NODPI_DECODED_BYTES = 100_000_000


def test_nodpi_bitmaps_stay_below_android_canvas_limit() -> None:
    """Prevent full-resolution nodpi resources from crashing older Android canvases."""
    oversized: list[str] = []
    for resource in ROOT.glob("android/*/src/main/res/drawable-nodpi/*"):
        if resource.suffix.lower() not in {".png", ".webp", ".jpg", ".jpeg"}:
            continue
        with Image.open(resource) as image:
            decoded_bytes = image.width * image.height * 4
            if decoded_bytes >= MAX_NODPI_DECODED_BYTES:
                oversized.append(
                    f"{resource.relative_to(ROOT)} ({image.width}x{image.height}, "
                    f"{decoded_bytes} decoded bytes)"
                )

    assert not oversized, (
        "Oversized drawable-nodpi bitmap(s) can trigger Android's "
        f"'Canvas: trying to draw too large' crash: {oversized}"
    )
