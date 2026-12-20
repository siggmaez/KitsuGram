#!/usr/bin/env python3
"""Builds a signed KitsuGram patch (.tgapatch for Android, .tgpcpatch for Windows).

usage: make_patch.py PLATFORM(android|windows) OLD NEW OUT FROM_VERSION TO_VERSION SIGNING_KEY.pem KGDIFF_BINARY
Format: see docs/PATCHES.md
"""
import hashlib
import struct
import subprocess
import sys
import tempfile
import zlib
import os

MAGIC = b"KGPATCH1"
PLATFORMS = {"android": 1, "windows": 2}


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        while True:
            chunk = f.read(1 << 20)
            if not chunk:
                break
            h.update(chunk)
    return h.digest()


def main():
    platform, old, new, out, ver_from, ver_to, key, kgdiff = sys.argv[1:9]
    pid = PLATFORMS[platform]
    old_sha, new_sha = sha256(old), sha256(new)
    with tempfile.TemporaryDirectory() as tmp:
        ops = os.path.join(tmp, "ops.bin")
        subprocess.check_call([kgdiff, old, new, ops])
        msg = os.path.join(tmp, "msg.bin")
        with open(msg, "wb") as f:
            f.write(MAGIC + bytes([pid]) + new_sha)
        sig = os.path.join(tmp, "sig.der")
        subprocess.check_call(["openssl", "dgst", "-sha256", "-sign", key, "-out", sig, msg])
        sig_bytes = open(sig, "rb").read()
        vf, vt = ver_from.encode(), ver_to.encode()
        with open(out, "wb") as o:
            o.write(MAGIC + bytes([pid]))
            o.write(struct.pack("<H", len(vf)) + vf)
            o.write(struct.pack("<H", len(vt)) + vt)
            o.write(old_sha + new_sha)
            o.write(struct.pack("<QQ", os.path.getsize(old), os.path.getsize(new)))
            o.write(struct.pack("<H", len(sig_bytes)) + sig_bytes)
            comp = zlib.compressobj(9)
            with open(ops, "rb") as f:
                while True:
                    chunk = f.read(1 << 22)
                    if not chunk:
                        break
                    o.write(comp.compress(chunk))
            o.write(comp.flush())
    print("patch %s: %d bytes (old %d, new %d)" % (out, os.path.getsize(out), os.path.getsize(old), os.path.getsize(new)))


if __name__ == "__main__":
    main()
