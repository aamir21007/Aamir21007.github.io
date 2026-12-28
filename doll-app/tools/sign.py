#!/usr/bin/env python3
"""Signs the app without any Android tools (APK Signature Scheme v2, understood by Android 7 and later).

    sign.py new  <key.enc>                 makes a signing key; prints the passphrase once
    sign.py sign <key.enc> <in.apk> <out.apk>   passphrase comes from $DOLL_KEY
    sign.py who  <key.enc>                 fingerprint of the certificate

Android only installs an update over the old app if both carry the same signature, so the key has to be kept.
It is stored encrypted (scrypt + AES-256-GCM); without the passphrase the file is useless.
Needs the Python package "cryptography".
"""
import datetime, hashlib, json, os, secrets, struct, sys, zipfile
from base64 import b64decode, b64encode
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.scrypt import Scrypt

ALG = 0x0103  # RSA, PKCS#1 v1.5, SHA-256
def u32(n): return struct.pack("<I", n)
def u64(n): return struct.pack("<Q", n)
def lp(b): return u32(len(b)) + b

def lock(phrase, salt): return Scrypt(salt=salt, length=32, n=1 << 17, r=8, p=1).derive("".join(phrase.split()).replace("-", "").lower().encode())

def new(path):
    if os.path.exists(path): sys.exit(f"{path} exists already; a new key could not update installed apps")
    key = rsa.generate_private_key(public_exponent=65537, key_size=3072); name = x509.Name([x509.NameAttribute(x509.NameOID.COMMON_NAME, "Dolls")]); now = datetime.datetime(2026, 1, 1)
    cert = x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key()).serial_number(x509.random_serial_number()).not_valid_before(now).not_valid_after(now + datetime.timedelta(days=365 * 60)).sign(key, hashes.SHA256())
    phrase = "-".join("".join(secrets.choice("abcdefghjkmnpqrstuvwxyz23456789") for _ in range(5)) for _ in range(5)); salt = secrets.token_bytes(16); nonce = secrets.token_bytes(12)
    der = key.private_bytes(serialization.Encoding.DER, serialization.PrivateFormat.PKCS8, serialization.NoEncryption())
    json.dump({"what": "Signing key of the doll app, encrypted. See tools/sign.py.", "salt": b64encode(salt).decode(), "nonce": b64encode(nonce).decode(), "key": b64encode(AESGCM(lock(phrase, salt)).encrypt(nonce, der, b"dolls")).decode(), "cert": b64encode(cert.public_bytes(serialization.Encoding.DER)).decode()}, open(path, "w"), indent=1)
    print(phrase)

def load(path):
    j = json.load(open(path)); salt, nonce, box, cert = (b64decode(j[k]) for k in ("salt", "nonce", "key", "cert"))
    der = AESGCM(lock(os.environ["DOLL_KEY"], salt)).decrypt(nonce, box, b"dolls"); return serialization.load_der_private_key(der, None), cert

def digest(parts):
    out = b""; n = 0
    for p in parts:
        for i in range(0, len(p), 1 << 20): c = p[i:i + (1 << 20)]; out += hashlib.sha256(b"\xa5" + u32(len(c)) + c).digest(); n += 1
    return hashlib.sha256(b"\x5a" + u32(n) + out).digest()

def split(apk):
    """Entries, central directory, end record; an older signature is left out."""
    e = apk.rfind(b"PK\x05\x06"); size, at = struct.unpack("<II", apk[e + 12:e + 20]); body = apk[:at]
    if body.endswith(b"APK Sig Block 42"): n = struct.unpack("<Q", body[-24:-16])[0]; body = body[:len(body) - n - 8]
    return body, apk[at:at + size], apk[e:]

def sign(keyfile, src, dst):
    key, cert = load(keyfile); body, cd, end = split(open(src, "rb").read())
    with zipfile.ZipFile(src) as z:
        # Android insists on uncompressed resources starting at a multiple of four.
        for i in z.infolist():
            h = struct.unpack("<HH", body[i.header_offset + 26:i.header_offset + 30]); start = i.header_offset + 30 + sum(h)
            if i.compress_type == 0 and i.file_size and start % (4096 if i.filename.endswith(".so") else 4): sys.exit(f"{i.filename} is not aligned")
    d = digest([body, cd, end[:16] + u32(len(body)) + end[20:]])
    data = lp(lp(u32(ALG) + lp(d))) + lp(lp(cert)) + lp(b"")
    pub = key.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
    signer = lp(data) + lp(lp(u32(ALG) + lp(key.sign(data, padding.PKCS1v15(), hashes.SHA256())))) + lp(pub)
    pair = u32(0x7109871A) + lp(lp(signer)); pairs = u64(len(pair)) + pair; n = len(pairs) + 24
    block = u64(n) + pairs + u64(n) + b"APK Sig Block 42"
    open(dst, "wb").write(body + block + cd + end[:16] + u32(len(body) + len(block)) + end[20:]); print(f"{dst}: {os.path.getsize(dst):,} bytes")

def who(path): print("SHA-256", hashlib.sha256(b64decode(json.load(open(path))["cert"])).hexdigest())

if __name__ == "__main__": {"new": new, "sign": sign, "who": who}[sys.argv[1]](*sys.argv[2:])
