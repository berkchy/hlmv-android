#!/usr/bin/env python3
"""Generate launcher icons from a square source logo.

Usage: python3 scripts/generate-launcher-icons.py <source-image>

Writes legacy density PNGs, the adaptive-icon foreground (432px, full-bleed
black background so it blends with the icon background color), and a
monochrome silhouette layer for themed icons (API 33+) derived from the
orange-on-black artwork's red channel.
"""

import sys

from PIL import Image

RES = "app/src/main/res"
DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    img = Image.open(sys.argv[1]).convert("RGB")
    width, height = img.size
    side = min(width, height)
    img = img.crop(
        ((width - side) // 2, (height - side) // 2, (width + side) // 2, (height + side) // 2)
    )

    for name, px in DENSITIES.items():
        img.resize((px, px), Image.LANCZOS).save(
            f"{RES}/mipmap-{name}/ic_launcher.png", optimize=True
        )
    img.resize((432, 432), Image.LANCZOS).save(
        f"{RES}/drawable/ic_launcher_foreground.png", optimize=True
    )

    red = img.split()[0]
    alpha = red.point(lambda v: 0 if v < 40 else min(255, (v - 30) * 2))
    mono = Image.new("RGBA", img.size, (0, 0, 0, 0))
    mono.putalpha(alpha)
    mono.resize((432, 432), Image.LANCZOS).save(
        f"{RES}/drawable/ic_launcher_foreground_monochrome.png", optimize=True
    )
    print("icons generated")


if __name__ == "__main__":
    main()
