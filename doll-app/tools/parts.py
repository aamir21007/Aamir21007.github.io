#!/usr/bin/env python3
"""Fetches the ready-made parts that are too big for the repository: the speech library, the ears that wait for a
name, the speaking voice and its word list. All of them are free, run on the phone alone and need no account.

    parts.py <app folder> [folder with downloads] [all]

Every file is checked against its fingerprint. "all" also unpacks the library for emulators. What comes out is left out
of the repository (see .gitignore); tools/pack.py puts the same files into an app that travelled without them.
"""
import hashlib, io, os, sys, tarfile, urllib.request, zipfile

BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"
EARS = "sherpa-onnx-kws-zipformer-zh-en-3M-2025-12-20"; VOICE = "kitten-nano-en-v0_8-int8"
FILES = {
    "library": (BASE + "v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar", "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087"),
    "ears": (BASE + f"kws-models/{EARS}.tar.bz2", "68447f4fbc67e70eee3a93961f36e81e98f47aef73ce7e7ca00885c6cd3616a6"),
    "voice": (BASE + f"tts-models/{VOICE}.tar.bz2", "6fa5be852612ce761094ba74ee6123b4fc4acfefa79bf64dc63acae4a83af2fd"),
    "words": (BASE + "tts-models/lexicon-en-us.txt", "8b67ae549a465eee78f92ecb74644ad90c3c58ce65f19c68baf85878a10ef73a"),
}
# What is taken out of the archives, and what it has to look like.
INSIDE = {
    "ears": {
        f"{EARS}/encoder-epoch-13-avg-2-chunk-16-left-64.int8.onnx": ("ears/encoder.onnx", "408bbd740838c42d5bf6d1c5b80b3c88b616c7860b92d980328b5b068c76ae48"),
        f"{EARS}/decoder-epoch-13-avg-2-chunk-16-left-64.onnx": ("ears/decoder.onnx", "63a22dd60f40fff082ac3e09afa507f6787da36df76ded2fbe145fa233e22c21"),
        f"{EARS}/joiner-epoch-13-avg-2-chunk-16-left-64.int8.onnx": ("ears/joiner.onnx", "190d4067b4cc20b72a42a1916e69d92052000fb7051a427ebb1bc72a69207dc1"),
        f"{EARS}/tokens.txt": ("ears/tokens.txt", "2d3f32311f9b692b964da3c90e830258d3e78e013cb0c992dbfb15cd5a1a71b0"),
    },
    "voice": {
        f"{VOICE}/model.int8.onnx": ("voice/model.onnx", "0ba1e21eda9c8bcc4a70ada7e0d27fefc9ba775aaa037547248ec71f9a3d9b7d"),
        f"{VOICE}/voices.bin": ("voice/voices.bin", "d520519c4a3519d44fcfcd943ed0b1e3c5da5cee0eea501d922fac1a93cd24dc"),
        f"{VOICE}/tokens.txt": ("voice/tokens.txt", "934a4188addc7665dd3410256bb622169242357fbb99d840d9351209b486dabb"),
    },
}

def check(name, data, want):
    got = hashlib.sha256(data).hexdigest()
    if want and got != want: sys.exit(f"{name} is not what it should be: {got}")
    return data

def fetch(url, want, store):
    p = os.path.join(store, url.split("/")[-1])
    if not os.path.exists(p):
        os.makedirs(store, exist_ok=True); print("fetching", url, flush=True)
        for n in range(4):
            try:
                with urllib.request.urlopen(url, timeout=120) as r, open(p + ".part", "wb") as f:
                    while True:
                        b = r.read(1 << 20)
                        if not b: break
                        f.write(b)
                os.replace(p + ".part", p); break
            except OSError as e:
                if n == 3: raise
                print("once more:", e, flush=True)
    return check(p, open(p, "rb").read(), want)

def put(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True); open(path, "wb").write(data); print(f"{len(data):>12,}  {path}")

def words(data):
    """One word a line with how it sounds, sorted, so that it can be searched without unpacking it: "hey hˈeɪ"."""
    all = {}
    for l in data.decode("utf-8").splitlines():
        w, _, s = l.partition(" || "); w = w.strip().lower(); s = s.replace(" ", "")
        if s and w and all_letters(w): all.setdefault(w, s)
    return "\n".join(f"{w} {all[w]}" for w in sorted(all, key=lambda x: x.encode())).encode("utf-8") + b"\n"
def all_letters(w): return all(c.isascii() and (c.isalpha() or c in "'-") for c in w)

def main(app, store, everything):
    a = os.path.join(app, "src/main/assets/speech"); j = os.path.join(app, "src/main/jniLibs")
    with zipfile.ZipFile(io.BytesIO(fetch(*FILES["library"], store))) as z:
        put(os.path.join(app, "libs/speech.jar"), z.read("classes.jar"))
        for n in z.namelist():
            if n.startswith("jni/") and n.endswith(".so") and (everything or n.split("/")[1] in ("arm64-v8a", "armeabi-v7a")): put(os.path.join(j, n[4:]), z.read(n))
    for part, inside in INSIDE.items():
        with tarfile.open(fileobj=io.BytesIO(fetch(*FILES[part], store)), mode="r:bz2") as t:
            for name, (to, want) in inside.items(): put(os.path.join(a, to), check(name, t.extractfile(name).read(), want))
    # The spotter wants a list with something in it. The real names come from the app.
    put(os.path.join(a, "ears/none.txt"), b"ZH TH ZH DH ZH TH :0.0 #0.99 @-\n")
    put(os.path.join(a, "words.txt"), words(fetch(*FILES["words"], store)))

if __name__ == "__main__": main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else os.path.expanduser("~/.cache/dolls"), "all" in sys.argv[3:])
