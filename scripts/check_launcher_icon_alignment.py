#!/usr/bin/env python3
"""Verify normal, round and themed launcher icons share identical artwork/scale.

Run with: python3 scripts/check_launcher_icon_alignment.py
No Android SDK or third-party packages required.
"""
from pathlib import Path
import struct
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1] / "app/src/main/res"
NS = "{http://schemas.android.com/apk/res/android}"


def drawable(element):
    return element.attrib.get(NS + "drawable")


foreground = ET.parse(ROOT / "drawable/ic_launcher_foreground.xml").getroot()
assert foreground.tag == "inset", "Foreground must have a single shared inset"
assert foreground.get(NS + "inset") == "13%", "Unexpected launcher icon scale"
bitmap = foreground.find("bitmap")
assert bitmap is not None
assert bitmap.get(NS + "src") == "@drawable/carprice_logo_black"
assert bitmap.get(NS + "gravity") == "fill"

logo_path = ROOT / "drawable-nodpi/carprice_logo_black.png"
with logo_path.open("rb") as f:
    header = f.read(24)
assert header[:8] == b"\x89PNG\r\n\x1a\n"
width, height = struct.unpack(">II", header[16:24])
assert width == height and width > 0, "Launcher artwork must be square"

for version in ("mipmap-anydpi-v26", "mipmap-anydpi-v33"):
    for variant in ("ic_launcher.xml", "ic_launcher_round.xml"):
        root = ET.parse(ROOT / version / variant).getroot()
        assert root.tag == "adaptive-icon"
        assert drawable(root.find("background")) == "@color/launcher_background"
        assert drawable(root.find("foreground")) == "@drawable/ic_launcher_foreground"
        monochrome = root.find("monochrome")
        if version == "mipmap-anydpi-v33":
            assert monochrome is not None
            assert drawable(monochrome) == "@drawable/ic_launcher_foreground", (
                f"{version}/{variant} monochrome no longer matches foreground"
            )
        else:
            assert monochrome is None

legacy = ET.parse(ROOT / "drawable/ic_launcher.xml").getroot()
assert any(drawable(node) == "@drawable/ic_launcher_foreground" for node in legacy.findall("item"))
assert not (ROOT / "drawable/ic_launcher_monochrome.xml").exists(), (
    "Unused independent monochrome scale must not be reintroduced"
)
print(f"PASS: adaptive, round, themed and fallback icons share artwork (PNG {width}x{height}, inset 13%)")
