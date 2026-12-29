#!/usr/bin/env python3
"""Takes the big ready-made parts (see parts.py) out of a built app, and puts them back in.

    pack.py thin  <in.apk> <out.apk>                without them it is small enough to travel through a build log
    pack.py whole <in.apk> <app folder> <out.apk>   with them, from where parts.py has put them

Everything else stays bit for bit what it was. Sign the result with sign.py.
"""
import os, struct, sys, zipfile, zlib

def big(name): return name.startswith("lib/") or name.startswith("assets/speech/")

def entries(path):
    """Name, method, checksum, both sizes and the bytes as they are in the file."""
    raw = open(path, "rb").read()
    with zipfile.ZipFile(path) as z:
        for i in z.infolist():
            n, x = struct.unpack("<HH", raw[i.header_offset + 26:i.header_offset + 30]); at = i.header_offset + 30 + n + x
            yield i.filename, i.compress_type, i.CRC, i.file_size, raw[at:at + i.compress_size]

def parts(app):
    for base, to in (("src/main/assets/speech", "assets/speech"), ("src/main/jniLibs", "lib")):
        for d, _, names in sorted(os.walk(os.path.join(app, base))):
            for n in sorted(names):
                p = os.path.join(d, n); data = open(p, "rb").read(); c = zlib.compressobj(9, zlib.DEFLATED, -15)
                yield to + "/" + os.path.relpath(p, os.path.join(app, base)).replace(os.sep, "/"), 8, zlib.crc32(data), len(data), c.compress(data) + c.flush()

def write(path, all):
    out = bytearray(); index = bytearray(); count = 0; day = (45 << 9) | (1 << 5) | 1
    for name, method, crc, size, data in all:
        n = name.encode(); at = len(out)
        # Android insists on uncompressed files starting at a multiple of four, native ones at a whole page.
        step = (16384 if name.endswith(".so") else 4) if method == 0 else 1; gap = -(at + 30 + len(n)) % step
        while 0 < gap < 4: gap += step
        extra = struct.pack("<HH", 0xD935, gap - 4) + b"\0" * (gap - 4) if gap else b""
        head = struct.pack("<HHHHHIIIH", 20, 0x0800, method, 0, day, crc, len(data), size, len(n))
        out += b"PK\x03\x04" + head + struct.pack("<H", len(extra)) + n + extra + data
        index += b"PK\x01\x02" + struct.pack("<H", 20) + head + struct.pack("<HHHHII", 0, 0, 0, 0, 0, at) + n; count += 1
    at = len(out); out += index + b"PK\x05\x06" + struct.pack("<HHHHIIH", 0, 0, count, count, len(index), at, 0)
    open(path, "wb").write(out); print(f"{path}: {len(out):,} bytes, {count} files")
    with zipfile.ZipFile(path) as z:
        if z.testzip(): sys.exit("something went wrong")

if __name__ == "__main__":
    if sys.argv[1] == "thin": write(sys.argv[3], (e for e in entries(sys.argv[2]) if not big(e[0])))
    else: write(sys.argv[4], [e for e in entries(sys.argv[2]) if not big(e[0])] + list(parts(sys.argv[3])))
