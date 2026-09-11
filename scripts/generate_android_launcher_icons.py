#!/usr/bin/env python3
"""Generate deterministic Android launcher assets from the approved Minduel icon."""

from __future__ import annotations

from pathlib import Path

from PIL import Image, ImageChops


ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "android" / "Assests" / "LauncherIcon-01.webp"
RESOURCES = ROOT / "android" / "app" / "src" / "main" / "res"
BACKGROUND = (249, 249, 252)
ADAPTIVE_CANVAS = 432
ADAPTIVE_SAFE_DIAMETER = 264  # 66dp safe zone on Android's 108dp adaptive canvas.
LEGACY_SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}


def transparent_artwork(source: Image.Image) -> Image.Image:
    rgba = source.convert("RGBA")
    flat_background = Image.new("RGBA", rgba.size, (*BACKGROUND, 255))
    difference = ImageChops.difference(rgba, flat_background).convert("RGB")
    bounds = difference.getbbox()
    if bounds is None:
        raise RuntimeError("launcher source contains no artwork")

    pixels = rgba.load()
    for y in range(rgba.height):
        for x in range(rgba.width):
            red, green, blue, original_alpha = pixels[x, y]
            distance = max(abs(red - BACKGROUND[0]), abs(green - BACKGROUND[1]), abs(blue - BACKGROUND[2]))
            # Preserve antialiased edges while removing the source's near-white canvas.
            foreground_alpha = max(0, min(255, round((distance - 3) * 255 / 15)))
            pixels[x, y] = (red, green, blue, min(original_alpha, foreground_alpha))

    alpha_bounds = rgba.getchannel("A").getbbox()
    if alpha_bounds is None:
        raise RuntimeError("launcher artwork became transparent")
    return rgba.crop(alpha_bounds)


def centered_canvas(artwork: Image.Image, canvas_size: int, artwork_size: int) -> Image.Image:
    scaled = artwork.copy()
    scaled.thumbnail((artwork_size, artwork_size), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    offset = ((canvas_size - scaled.width) // 2, (canvas_size - scaled.height) // 2)
    canvas.alpha_composite(scaled, offset)
    return canvas


def save_png(image: Image.Image, destination: Path) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    image.save(destination, "PNG", optimize=True)


def generate() -> None:
    artwork = transparent_artwork(Image.open(SOURCE))

    foreground = centered_canvas(artwork, ADAPTIVE_CANVAS, ADAPTIVE_SAFE_DIAMETER)
    foreground_path = RESOURCES / "drawable-nodpi" / "launcher_icon_foreground_art.png"
    save_png(foreground, foreground_path)

    monochrome = Image.new("RGBA", foreground.size, (255, 255, 255, 0))
    monochrome.putalpha(foreground.getchannel("A"))
    save_png(monochrome, RESOURCES / "drawable-nodpi" / "launcher_icon_monochrome_art.png")

    for directory, size in LEGACY_SIZES.items():
        # The approved source uses an approximately 88% visible-artwork keyline.
        legacy = centered_canvas(artwork, size, round(size * 0.88))
        save_png(legacy, RESOURCES / directory / "ic_launcher.png")
        save_png(legacy, RESOURCES / directory / "ic_launcher_round.png")

    bounds = foreground.getchannel("A").getbbox()
    if bounds is None:
        raise RuntimeError("generated adaptive foreground is empty")
    visible_diameter = max(bounds[2] - bounds[0], bounds[3] - bounds[1])
    if visible_diameter > ADAPTIVE_SAFE_DIAMETER:
        raise RuntimeError("adaptive launcher artwork exceeds the 66dp safe zone")
    print(f"Generated launcher assets; adaptive visible diameter={visible_diameter}/{ADAPTIVE_CANVAS}px")


if __name__ == "__main__":
    generate()
