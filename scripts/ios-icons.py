#!/usr/bin/env python3
"""Renders the iOS app icon and launch image from the Android launcher artwork.

Source: app/src/main/res/drawable/ic_launcher_background.xml and ic_launcher_foreground.xml (the
"Star player" adaptive icon, task 557), drawn by design/logo/build_logo.py's own VectorDrawable
renderer. iOS masks the icon itself, so the 1024 px icon is what an Android launcher shows: the
middle 72 of the 108 dp canvas, unmasked and opaque. The launch image is the same icon in a circle.
Usage: python3 scripts/ios-icons.py (writes into iosApp/iosApp/Assets.xcassets; needs Pillow).
"""

import importlib.util
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
DRAWABLES = ROOT / "app" / "src" / "main" / "res" / "drawable"
ASSETS = ROOT / "iosApp" / "iosApp" / "Assets.xcassets"


def build_logo():
    spec = importlib.util.spec_from_file_location("build_logo", ROOT / "design" / "logo" / "build_logo.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def main() -> None:
    logo = build_logo()
    # The launcher's squircle mask is skipped below; iOS applies its own.
    full = round(1024 * 108 / 72) * logo.SS
    layers = logo.render_vector(DRAWABLES / "ic_launcher_background.xml", full)
    layers = Image.alpha_composite(layers, logo.render_vector(DRAWABLES / "ic_launcher_foreground.xml", full))
    inset = (full - 1024 * logo.SS) // 2
    icon = layers.crop((inset, inset, inset + 1024 * logo.SS, inset + 1024 * logo.SS))
    # App Store icons must be opaque.
    icon.resize((1024, 1024), Image.LANCZOS).convert("RGB").save(ASSETS / "AppIcon.appiconset" / "icon-1024.png")
    # Launch image: the icon in a circle, 120 pt like Android's splash icon.
    for scale in (1, 2, 3):
        suffix = "" if scale == 1 else f"@{scale}x"
        logo.launcher_icon(DRAWABLES.parent / "drawable", 120 * scale, "circle").save(
            ASSETS / "LaunchIcon.imageset" / f"launch-icon{suffix}.png"
        )


if __name__ == "__main__":
    main()
