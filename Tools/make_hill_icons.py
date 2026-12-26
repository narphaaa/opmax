#!/usr/bin/env python3
"""Draws the app icons: a sun over two hills, once per theme in light and dark.

    python3 Tools/make_hill_icons.py            Android
    python3 Tools/make_hill_icons.py --apple    iPhone, Mac and Watch, and the logo. Needs rsvg-convert

Sun, back hill and (in light) sky are the theme's own colours from Look.kt; AppIconTest checks they
stay that way. Android masks the 108 unit canvas down to its middle 72, so the picture is drawn on a
108 grid, shrunk by a third into that middle, and its hills run on past the edges for the launcher
to slide about.
"""
import os
import subprocess
import sys

RES = os.path.join(os.path.dirname(__file__), "..", "android", "app", "src", "main", "res")

# file suffix: sky, sun, back hill, front hill
ICONS = {
    "green": ("#FFC0CB", "#E93F27", "#2F7D5B", "#12362B"),
    "green_dark": ("#0F2A21", "#FF5B3E", "#2C6F52", "#0A1B15"),
    "plum": ("#FFB9C6", "#E93F27", "#8B4A86", "#3E1D40"),
    "plum_dark": ("#2B162E", "#FF5B3E", "#74407A", "#1A0C1C"),
    "blue": ("#FFC0CB", "#E93F27", "#3B72AC", "#152C4C"),
    "blue_dark": ("#10223C", "#FF5B3E", "#2F5F97", "#0A1526"),
    "gold": ("#F3DFB0", "#C48C1F", "#55585F", "#1E1F23"),
    "gold_dark": ("#17171A", "#E6BD5E", "#8A6A24", "#2C2C31"),
}

SUN = "M41,49a19,19 0 1,0 38,0a19,19 0 1,0 -38,0z"
RIDGE = "M-40,88C-30,88 -18,78 0,64C18,50 32,54 50,63C68,72 86,74 108,56C130,38 140,40 150,44"
BACK = RIDGE + "V150H-40Z"
FRONT = "M-40,98C-30,98 -22,94 0,84C22,74 40,80 58,84C76,88 92,88 108,78C124,68 140,70 150,72V150H-40Z"
NOTE = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Drawn by Tools/make_hill_icons.py: change it there. -->\n'
CANVAS = """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:translateX="18" android:translateY="18" android:scaleX="0.6667" android:scaleY="0.6667">
%s    </group>
</vector>
"""


def shape(path, colour, alpha=None):
    extra = f' android:fillAlpha="{alpha}"' if alpha else ""
    return f'        <path android:fillColor="{colour}"{extra} android:pathData="{path}"/>\n'


def write(folder, name, text):
    with open(os.path.join(RES, folder, name + ".xml"), "w") as f:
        f.write(NOTE + text)


def svg(name, size=1024, margin=0, radius=0):
    """The same picture for Apple, whose icons are one square with no layers. The Mac wants its own rounded tile."""
    sky, sun, back, front = ICONS[name]
    tile = size - 2 * margin
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 {size} {size}">'
            f'<clipPath id="t"><rect x="{margin}" y="{margin}" width="{tile}" height="{tile}" rx="{radius}"/></clipPath>'
            f'<g clip-path="url(#t)"><rect width="{size}" height="{size}" fill="{sky}"/>'
            f'<g transform="translate({margin} {margin}) scale({tile / 108:.5f})">'
            f'<path fill="{sun}" d="{SUN}"/><path fill="{back}" d="{BACK}"/><path fill="{front}" d="{FRONT}"/></g></g></svg>\n')


def apple():
    root = os.path.join(os.path.dirname(__file__), "..")

    def png(path, size, text, opaque=True):
        extra = ["--background-color", "#000"] if opaque else []
        subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(size), *extra, "-o", os.path.join(root, path)],
                       input=text.encode(), check=True)

    ios = "StrandiOS/Resources/"
    png(ios + "Assets.xcassets/AppIcon.appiconset/icon_1024.png", 1024, svg("green"))
    png(ios + "Assets.xcassets/AppIcon-Navy.appiconset/icon_1024.png", 1024, svg("blue_dark"))
    for scale in (2, 3):
        png(f"{ios}AltIcons/NavyTitanium@{scale}x.png", 60 * scale, svg("blue_dark"))
    png("OpmaxWatch/Assets.xcassets/AppIcon.appiconset/AppIcon1024.png", 1024, svg("green"))
    mac = svg("green", margin=100, radius=185)
    for points in (16, 32, 128, 256, 512):
        for scale, end in ((1, ""), (2, "@2x")):
            png(f"Strand/Resources/Assets.xcassets/AppIcon.appiconset/icon_{points}x{points}{end}.png",
                points * scale, mac, opaque=False)
    with open(os.path.join(root, "docs/assets/logo.svg"), "w") as f:
        f.write(svg("green", size=512, radius=112))


def main():
    if "--apple" in sys.argv:
        return apple()
    for name, (sky, sun, back, front) in ICONS.items():
        write("drawable", f"ic_hill_{name}", CANVAS % (shape(SUN, sun) + shape(BACK, back) + shape(FRONT, front)))
        launcher = "ic_launcher" if name == "green" else f"ic_launcher_{name}"
        write("mipmap-anydpi-v26", launcher, f"""<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_hill_sky_{name}" />
    <foreground android:drawable="@drawable/ic_hill_{name}" />
    <monochrome android:drawable="@drawable/ic_hill_mono" />
</adaptive-icon>
""")
    # One colour for Android's themed icons. The sun is cut off at the ridge, or it would show through.
    above = RIDGE + "V-40H-40Z"
    write("drawable", "ic_hill_mono", CANVAS % (
        f'        <group>\n        <clip-path android:pathData="{above}"/>\n' + shape(SUN, "#FFFFFFFF") + "        </group>\n"
        + shape(BACK, "#FFFFFFFF", 0.5) + shape(FRONT, "#FFFFFFFF")))
    skies = "".join(f'    <color name="ic_hill_sky_{n}">{c[0]}</color>\n' for n, c in ICONS.items())
    write("values", "ic_hill_colors", f"<resources>\n{skies}</resources>\n")


if __name__ == "__main__":
    main()
