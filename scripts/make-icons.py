#!/usr/bin/env python3
"""Makes the icon of each system (.png, .ico, .icns) from the app icon. Needs Pillow (pip install pillow)."""
import sys
from pathlib import Path
from PIL import Image

root = Path(__file__).resolve().parent.parent
source = Image.open(root / "src/main/resources/static/icons/icon-512.png").convert("RGBA")
out = Path(sys.argv[1] if len(sys.argv) > 1 else root / "target/icons")
out.mkdir(parents=True, exist_ok=True)
source.resize((512, 512), Image.LANCZOS).save(out / "simplelingo.png")
source.save(out / "simplelingo.ico", sizes=[(16, 16), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
source.save(out / "simplelingo.icns")
print(f"icons in {out}")
