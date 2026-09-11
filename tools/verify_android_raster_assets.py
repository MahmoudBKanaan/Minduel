#!/usr/bin/env python3
"""Reject Android raster resources that would decode into oversized bitmaps."""

from __future__ import annotations

import argparse
import struct
from pathlib import Path

MAX_NODPI_EDGE = 1440
MAX_DECODED_BYTES = 12 * 1024 * 1024
RENDERED_EDGE_BUDGETS = {
    "auth_credential.webp": 128,
    "auth_user.webp": 128,
    "auth_password.webp": 128,
    "auth_protection.webp": 128,
    "auth_google.webp": 512,
    "auth_meta.webp": 512,
    "auth_passkey.webp": 512,
}


def png_dimensions(data: bytes) -> tuple[int, int]:
    if data[:8] != b"\x89PNG\r\n\x1a\n" or len(data) < 24:
        raise ValueError("invalid PNG")
    return struct.unpack(">II", data[16:24])


def webp_dimensions(data: bytes) -> tuple[int, int]:
    if len(data) < 30 or data[:4] != b"RIFF" or data[8:12] != b"WEBP":
        raise ValueError("invalid WebP")
    offset = 12
    while offset + 8 <= len(data):
        kind = data[offset : offset + 4]
        size = struct.unpack("<I", data[offset + 4 : offset + 8])[0]
        payload = data[offset + 8 : offset + 8 + size]
        if kind == b"VP8X" and len(payload) >= 10:
            return 1 + int.from_bytes(payload[4:7], "little"), 1 + int.from_bytes(payload[7:10], "little")
        if kind == b"VP8L" and len(payload) >= 5 and payload[0] == 0x2F:
            bits = int.from_bytes(payload[1:5], "little")
            return (bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1
        if kind == b"VP8 " and len(payload) >= 10 and payload[3:6] == b"\x9d\x01\x2a":
            return struct.unpack("<H", payload[6:8])[0] & 0x3FFF, struct.unpack("<H", payload[8:10])[0] & 0x3FFF
        offset += 8 + size + (size & 1)
    raise ValueError("WebP dimensions unavailable")


def dimensions(path: Path) -> tuple[int, int]:
    data = path.read_bytes()
    return png_dimensions(data) if path.suffix.lower() == ".png" else webp_dimensions(data)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("android_root", type=Path)
    root = parser.parse_args().android_root.resolve()
    failures: list[str] = []
    checked = 0
    for path in sorted(root.rglob("*")):
        if path.suffix.lower() not in {".png", ".webp"} or "build" in path.parts or "artwork-source" in path.parts:
            continue
        if not {"src", "main", "res"}.issubset(path.parts):
            continue
        checked += 1
        try:
            width, height = dimensions(path)
        except ValueError as error:
            failures.append(f"{path.relative_to(root)}: {error}")
            continue
        decoded = width * height * 4
        rendered_edge_budget = RENDERED_EDGE_BUDGETS.get(path.name)
        if rendered_edge_budget is not None and max(width, height) > rendered_edge_budget:
            failures.append(
                f"{path.relative_to(root)}: rendered edge {max(width, height)} > {rendered_edge_budget}"
            )
        if "drawable-nodpi" in path.parts and max(width, height) > MAX_NODPI_EDGE:
            failures.append(f"{path.relative_to(root)}: nodpi edge {max(width, height)} > {MAX_NODPI_EDGE}")
        if decoded > MAX_DECODED_BYTES:
            failures.append(f"{path.relative_to(root)}: decoded size {decoded / 1024 / 1024:.1f} MiB > 12 MiB")
    if failures:
        print("Android raster budget failed:\n" + "\n".join(failures))
        return 1
    print(f"Android raster budget passed for {checked} resources")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
