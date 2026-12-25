#!/usr/bin/env python3
"""
Builds a menu button (a Haven .res file) from a 40x40 PNG.

A .res file is: the text "Haven Resource 1", a 16-bit version, then layers. Each layer is a NUL-terminated type name,
a 32-bit length and that many bytes. All numbers are little-endian. A button needs two layers:

  action  parent-resource NUL, parent-version(u16), tooltip NUL, prerequisite-skill NUL (empty), hotkey(u16), count(u16),
          then `count` NUL-terminated strings. When the first is "@", the client hands the press to the plugin that
          registered itself under the second.
  image   z(i16) subz(i16) flags(u8) id(i16) offset-x(i16) offset-y(i16), then PNG bytes.

Leave the parent empty and set it from the plugin (see RadarPlugin.button): a parent named here must have exactly the
version named here, or the client can crash. Raise --version with every change to a button.

  python3 tools/make_res.py res/paginae/radarplus/window.res --parent "" --key radarplus --tooltip "Radar Plus"
  python3 tools/make_res.py res/paginae/radarplus/point.res --parent "" --key radarpoint \\
          --tooltip "Point at something for the radar" --icon tools/point.png
"""
import argparse
import os
import struct
import sys


def cstr(s):
    return s.encode("utf-8") + b"\0"


def layer(name, data):
    return cstr(name) + struct.pack("<i", len(data)) + data


def build(parent, parent_ver, tooltip, key, hotkey, png, version):
    ad = ["@", key]
    action = cstr(parent) + struct.pack("<H", parent_ver) + cstr(tooltip) + cstr("")
    action += struct.pack("<HH", hotkey, len(ad)) + b"".join(cstr(a) for a in ad)
    image = struct.pack("<hhBhhh", 0, 0, 0, -1, 0, 0) + png
    return b"Haven Resource 1" + struct.pack("<H", version) + layer("action", action) + layer("image", image)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out", help="the .res file to write")
    ap.add_argument("--parent", default="", help="menu folder the button lives in; best left empty")
    ap.add_argument("--parent-version", type=int, default=0,
                    help="must be the version the client has")
    ap.add_argument("--tooltip", required=True)
    ap.add_argument("--key", required=True)
    ap.add_argument("--hotkey", default="", help="a single character, or empty for none")
    ap.add_argument("--version", type=int, default=1)
    ap.add_argument("--icon", help="PNG file to use instead of icon.png next to this script")
    a = ap.parse_args()

    png = open(a.icon or os.path.join(os.path.dirname(os.path.abspath(__file__)), "icon.png"), "rb").read()
    hk = ord(a.hotkey[0]) if a.hotkey else 0
    data = build(a.parent, a.parent_version, a.tooltip, a.key, hk, png, a.version)
    with open(a.out, "wb") as f:
        f.write(data)
    print("wrote %s (%d bytes): parent=%s tooltip=%r key=%s" % (a.out, len(data), a.parent, a.tooltip, a.key))


if __name__ == "__main__":
    sys.exit(main())
