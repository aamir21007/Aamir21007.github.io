#!/usr/bin/env python3
"""Writes every name-and-icon pair as a launcher entry.

Android only lets an app change its name or icon by switching between entries that were built in, so all pairs
are listed here once. The entry names must stay the same forever: home screens remember them.
"""
import pathlib, re

NAMES = {"dollop": "Dollop", "poppet": "Poppet", "pipsqueak": "Pipsqueak", "mumbles": "Mumbles", "boopling": "Boopling", "cubbit": "Cubbit", "nubbins": "Nubbins"}
ICONS = ["pom", "miso", "lolo", "boba", "puddle", "ember", "dot", "quip", "coral", "dune", "rumpus", "night"]
FIRST = ("dollop", "pom")

root = pathlib.Path(__file__).resolve().parent.parent / "app/src/main"
out = []
for n, label in NAMES.items():
    for i in ICONS:
        out.append(f'''        <activity-alias android:name=".Look_{n}_{i}" android:targetActivity=".MainActivity" android:exported="true" android:enabled="{str((n, i) == FIRST).lower()}" android:label="{label}" android:icon="@mipmap/ic_{i}" android:roundIcon="@mipmap/ic_{i}">
            <intent-filter><action android:name="android.intent.action.MAIN" /><category android:name="android.intent.category.LAUNCHER" /></intent-filter>
            <meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts" />
        </activity-alias>''')
m = root / "AndroidManifest.xml"
text = m.read_text()
text = re.sub(r"(<!-- looks:start -->\n).*?(\s*<!-- looks:end -->)", lambda k: k.group(1) + "\n".join(out) + k.group(2), text, flags=re.S)
m.write_text(text)
for i in ICONS:
    (root / "res/mipmap-anydpi-v26" / f"ic_{i}.xml").write_text(f'''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_{i}_back" />
    <foreground android:drawable="@drawable/ic_{i}_front" />
    <monochrome android:drawable="@drawable/ic_{i}_mono" />
</adaptive-icon>
''')
print(len(out), "launcher entries")
