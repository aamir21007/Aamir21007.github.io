#!/usr/bin/env python3
"""Turns some of the app's dot icons into Android drawables, for the places the system draws itself:
shortcuts, quick-settings tiles and the status bar. Source of the dots: ui/Pixels.kt."""
import pathlib, re

root = pathlib.Path(__file__).resolve().parent.parent / "app/src/main"
art = {m[1]: [l.strip() for l in m[2].strip("\n").split("\n")] for m in re.finditer(r'"(\w+)" to g\("""\n(.*?)"""\)', (root / "kotlin/io/github/aamir21007/dolls/ui/Pixels.kt").read_text(), re.S)}

def path(rows, ch):
    out = []
    for y, row in enumerate(rows):
        for m in re.finditer(re.escape(ch) + "+", row): out.append(f"M{m.start()},{y}h{len(m[0])}v1h-{len(m[0])}z")
    return "".join(out)

def vector(name, glyph, ink, fill, alpha):
    r = art[glyph]
    (root / "res/drawable" / f"{name}.xml").write_text(f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="16" android:viewportHeight="16">
    <path android:fillColor="{ink}" android:pathData="{path(r, '#')}" />
    <path android:fillColor="{fill}" android:fillAlpha="{alpha}" android:pathData="{path(r, 'o')}" />
</vector>
''')

vector("tile_mute", "mute", "#FFFFFF", "#FFFFFF", 0.4)
for n in ("mic", "mute", "hanger"):
    vector(f"dots_{n}", n, "#12303C", "#F0825A", 1)
    (root / "res/drawable" / f"short_{n}.xml").write_text(f'''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/short_back" />
    <foreground><inset android:drawable="@drawable/dots_{n}" android:inset="33%" /></foreground>
</adaptive-icon>
''')
print("drawables written")
