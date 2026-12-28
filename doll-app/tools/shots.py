#!/usr/bin/env python3
"""Takes the pictures out of a log written by phonetest.py:  shots.py <log> <folder>"""
import base64, pathlib, re, sys
log, out = sys.argv[1], pathlib.Path(sys.argv[2]); out.mkdir(parents=True, exist_ok=True); name = None; n = 0; loud = False
for line in open(log, errors="replace"):
    l = re.sub(r"^\ufeff?\d{4}-\d\d-\d\dT[\d:.]+Z ", "", line.rstrip("\n"))
    if l.startswith("===SHOT "): name = l[8:].strip(); data = []
    elif l.startswith("===END") and name: (out / f"{name}.jpg").write_bytes(base64.b64decode("".join(data))); name = None; n += 1
    elif name: data.append(l.strip())
    elif l.startswith("===CRASHES"): loud = True; print(l)
    elif loud or l.startswith(">> "): print(l[:400]); loud = loud and not l.startswith("===WARNINGS")
print(n, "pictures")
