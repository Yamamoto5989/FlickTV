#!/usr/bin/env python3
"""Mozc OSS辞書 → dict.bin / matrix.bin
usage: make_dict.py <dictionary_ossのフォルダ> <出力先assets>"""
import struct, sys, os
from array import array

src, out = sys.argv[1], sys.argv[2]
words = {}
for i in range(10):
    with open(os.path.join(src, f"dictionary{i:02d}.txt"), encoding="utf-8") as f:
        for line in f:
            key, lid, rid, cost, value = line.rstrip("\n").split("\t")[:5]
            if len(key.encode("utf-16-be")) // 2 > 255 or len(value.encode("utf-16-be")) // 2 > 255:
                continue
            words.setdefault(key, []).append((int(cost), int(lid), int(rid), value))

keys = sorted(words, key=lambda k: k.encode("utf-16-be"))
offsets, blob = [], bytearray()
base = 4 + 4 * len(keys)
for k in keys:
    offsets.append(base + len(blob))
    kb = k.encode("utf-16-be")
    entries = sorted(words[k])[:100]
    blob += struct.pack(">B", len(kb) // 2) + kb + struct.pack(">h", len(entries))
    for cost, lid, rid, value in entries:
        vb = value.encode("utf-16-be")
        blob += struct.pack(">hhhB", lid, rid, min(cost, 32767), len(vb) // 2) + vb
with open(os.path.join(out, "dict.bin"), "wb") as f:
    f.write(struct.pack(f">i{len(keys)}i", len(keys), *offsets))
    f.write(blob)

with open(os.path.join(src, "connection_single_column.txt")) as f:
    size = int(f.readline())
    m = array("h", (int(x) for x in f))
assert len(m) == size * size
if sys.byteorder == "little":
    m.byteswap()
with open(os.path.join(out, "matrix.bin"), "wb") as f:
    f.write(struct.pack(">H", size))
    f.write(m.tobytes())
print(len(keys), "keys,", size, "ids")
