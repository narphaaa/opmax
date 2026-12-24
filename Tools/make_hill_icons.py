#!/usr/bin/env python3
"""Draws the Android launcher icons: a sun over two hills, once per theme in light and dark.

    python3 Tools/make_hill_icons.py

Sun, back hill and (in light) sky are the theme's own colours from Look.kt; AppIconTest checks they
stay that way. Android masks the 108 unit canvas down to its middle 72, so the picture is drawn on a
108 grid, shrunk by a third into that middle, and its hills run on past the edges for the launcher
to slide about.
"""
import os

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


def main():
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
